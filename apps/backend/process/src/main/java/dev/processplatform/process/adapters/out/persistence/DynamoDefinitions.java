package dev.processplatform.process.adapters.out.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: toda gravação é uma transação (ADR 0039). A criação grava a
 * definição, a reserva do nome e a primeira revisão; a edição confere a
 * revisão da definição lida e, se o nome muda, troca a reserva; o rascunho só
 * move o ponteiro se a revisão corrente ainda for a lida. A lista sai do
 * índice {@code gsi1}, que o DynamoDB atualiza logo depois da escrita: um
 * processo recém-criado pode levar um instante para aparecer nela.
 */
@ApplicationScoped
public class DynamoDefinitions implements Definitions {

  static final int PAGE_SIZE = 50;
  private static final int DEFINITION_ACTION = 0;
  private static final int NAME_ACTION = 1;
  private static final String NAME_TAKEN = "Já existe um processo com este"
      + " nome.";
  private static final String CHANGED = "O processo mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String STALE_DRAFT = "O rascunho mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String EXISTS = "O processo já existe.";
  private static final String INVALID_CURSOR = "O cursor não é desta lista.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoTransactions transactions;
  private final Clock clock;

  DynamoDefinitions(DynamoDbAsyncClient dynamo, TableName table,
      DynamoTransactions transactions, Clock clock) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.transactions = transactions;
    this.clock = clock;
  }

  @Override
  public Uni<ProcessSummary> find(WorkspaceId workspace, ProcessId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.definitionKey(workspace, id)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? ProcessItems.summary(response.item())
            : null);
  }

  @Override
  public Uni<Page<ProcessSummary>> list(WorkspaceId workspace,
      boolean archived, String cursor) {
    String listing = ProcessTable.listing(workspace, archived);
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .indexName(ProcessTable.BY_NAME_INDEX)
        .keyConditionExpression("gsi1pk = :listing")
        .expressionAttributeValues(
            Map.of(":listing", Attributes.text(listing)))
        .limit(PAGE_SIZE);
    if (cursor != null) {
      request.exclusiveStartKey(ProcessCursors.decode(cursor, listing));
    }
    QueryRequest query = request.build();
    return Uni.createFrom().completionStage(() -> dynamo.query(query))
        .map(response -> new Page<>(
            response.items().stream().map(ProcessItems::summary).toList(),
            response.hasLastEvaluatedKey()
                ? ProcessCursors.encode(response.lastEvaluatedKey())
                : null));
  }

  @Override
  public Uni<ProcessNames> names(WorkspaceId workspace) {
    return Uni.combine().all()
        .unis(namesIn(ProcessTable.listing(workspace, false)),
            namesIn(ProcessTable.listing(workspace, true)))
        .with((active, archived) -> {
          List<ProcessNames.Taken> taken = new ArrayList<>(active);
          taken.addAll(archived);
          return new ProcessNames(taken);
        });
  }

  @Override
  public Uni<List<DraftRevision>> revisions(WorkspaceId workspace,
      ProcessId id) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(":pk",
            Attributes.text(ProcessTable.partition(workspace, id)), ":prefix",
            Attributes.text(ProcessTable.REVISION_PREFIX)))
        .scanIndexForward(false).consistentRead(true).build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        ProcessItems::draftRevision);
  }

  /**
   * WHY: a consulta pede um item a mais para só emitir o cursor quando há
   * outra página.
   */
  @Override
  public Uni<Page<DraftRevision>> revisions(WorkspaceId workspace,
      ProcessId id, int limit, String cursor) {
    String partition = ProcessTable.partition(workspace, id);
    QueryRequest.Builder request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(":pk", Attributes.text(partition),
            ":prefix", Attributes.text(ProcessTable.REVISION_PREFIX)))
        .scanIndexForward(false).consistentRead(true).limit(limit + 1);
    if (cursor != null) {
      request.exclusiveStartKey(ProcessTable.keyOf(partition,
          ProcessTable.revision(numberOfCursor(cursor))));
    }
    QueryRequest query = request.build();
    return Uni.createFrom().completionStage(() -> dynamo.query(query))
        .map(response -> pageOf(response.items().stream()
            .map(ProcessItems::draftRevision).toList(), limit));
  }

  @Override
  public Uni<DraftRevision> revision(WorkspaceId workspace, ProcessId id,
      long number) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.keyOf(ProcessTable.partition(workspace, id),
            ProcessTable.revision(number)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? ProcessItems.draftRevision(response.item())
            : null);
  }

  private static long numberOfCursor(String cursor) {
    if (!cursor.matches("\\d{1,18}")) {
      throw ProcessError.invalidInput(INVALID_CURSOR);
    }
    return Long.parseLong(cursor);
  }

  private static Page<DraftRevision> pageOf(List<DraftRevision> found,
      int limit) {
    if (found.size() <= limit) {
      return new Page<>(found, null);
    }
    List<DraftRevision> items = found.subList(0, limit);
    return new Page<>(items, Long.toString(items.get(limit - 1).number()));
  }

  @Override
  public Uni<ProcessSummary> create(ProcessSummary created,
      CommandContext context) {
    ProcessSummary stored = firstRevision(created);
    return transactions
        .writeOnceWithoutRevision(creation(stored), imageOf(stored),
            stored.workspace(),
            context, this::refuseCreation)
        .replaceWith(stored);
  }

  @Override
  public Uni<ProcessSummary> duplicate(ProcessSummary copy,
      CommandContext context) {
    ProcessSummary stored = revised(copy,
        copy.definition().revision().next());
    TransactWriteItem receipt = ReceiptItems.write(table, copy.workspace(),
        context, ProcessItems.definition(stored,
            stored.definition().revision()),
        clock.instant());
    return transactions
        .writeWithReceiptWithoutRevision(creation(stored), receipt,
            copy.workspace(),
            context, this::refuseCreation)
        .map(winner -> winner == null
            ? stored
            : winner.result(ProcessSummary.class));
  }

  @Override
  public Uni<ProcessSummary> save(ProcessSummary read,
      ProcessDefinition changed, Instant at, CommandContext context) {
    Revision next = read.definition().revision().next();
    ProcessSummary saved = editedSummary(read, changed, next, at);
    return transactions
        .writeOnce(edition(read, saved, next, at), imageOf(saved),
            read.workspace(), context, this::refuseEdit)
        .replaceWith(saved);
  }

  @Override
  public Uni<ProcessSummary> saveDraft(ProcessSummary read,
      ProcessDefinition.DraftSaved saved, CommandContext context) {
    ProcessSummary written = draftedSummary(saved);
    return transactions
        .writeOnce(drafting(read, saved.revision()), imageOf(written),
            read.workspace(), context, this::refuseDraft)
        .replaceWith(written);
  }

  private ProcessSummary firstRevision(ProcessSummary created) {
    return revised(created, created.definition().revision().next());
  }

  private static ProcessSummary editedSummary(ProcessSummary read,
      ProcessDefinition changed, Revision next, Instant at) {
    return new ProcessSummary(revisedDefinition(changed, next),
        read.draftRevision(), at);
  }

  private static ProcessSummary draftedSummary(
      ProcessDefinition.DraftSaved saved) {
    return new ProcessSummary(saved.definition(), saved.revision(),
        saved.revision().savedAt());
  }

  private static Map<String, AttributeValue> imageOf(ProcessSummary summary) {
    return ProcessItems.definition(summary, summary.definition().revision());
  }

  private List<TransactWriteItem> drafting(ProcessSummary read,
      DraftRevision revision) {
    Changes pointer = new Changes()
        .set(ProcessItems.DRAFT_ID, Attributes.text(revision.id().value()))
        .set(ProcessItems.DRAFT_NUMBER, Attributes.number(revision.number()))
        .set(ProcessItems.DRAFT_AUTHOR,
            Attributes.text(revision.author().value()))
        .set(ProcessItems.DRAFT_SAVED_AT,
            Attributes.instant(revision.savedAt()))
        .set(ProcessItems.DRAFT_HASH,
            Attributes.text(revision.graphHash().value()))
        .set(ProcessItems.UPDATED_AT, Attributes.instant(revision.savedAt()))
        .require(ProcessItems.DRAFT_ID,
            Attributes.text(read.draftRevision().id().value()));
    List<TransactWriteItem> actions = List.of(
        TransactWriteItem.builder()
            .update(pointer.toUpdate(table,
                ProcessTable.definitionKey(read.workspace(), read.id())))
            .build(),
        ProcessTable.putAbsent(table, ProcessItems
            .draftRevision(read.workspace(), read.id(), revision)));
    return actions;
  }

  private Throwable refuseDraft(TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, DEFINITION_ACTION)
        ? ProcessError.preconditionFailed(STALE_DRAFT)
        : ProcessError.conflict(EXISTS);
  }

  private Uni<List<ProcessNames.Taken>> namesIn(String listing) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .indexName(ProcessTable.BY_NAME_INDEX)
        .keyConditionExpression("gsi1pk = :listing")
        .expressionAttributeValues(
            Map.of(":listing", Attributes.text(listing)))
        .build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        item -> new ProcessNames.Taken(
            new ProcessId(Attributes.text(item, "id")),
            Attributes.text(item, "name"),
            Attributes.flag(item, "archived")));
  }

  private List<TransactWriteItem> creation(ProcessSummary stored) {
    return List.of(
        ProcessTable.putAbsent(table,
            ProcessItems.definition(stored, stored.definition().revision())),
        ProcessTable.putAbsent(table,
            ProcessItems.reservation(stored.definition())),
        ProcessTable.putAbsent(table,
            ProcessItems.draftRevision(stored.workspace(),
                stored.id(), stored.draftRevision())));
  }

  private List<TransactWriteItem> edition(ProcessSummary read,
      ProcessSummary saved, Revision next, Instant at) {
    ProcessDefinition definition = saved.definition();
    Changes changes = new Changes()
        .set("name", Attributes.text(definition.name()))
        .set("nameKey", Attributes.text(definition.nameKey()))
        .set("archived", Attributes.flag(definition.archived()))
        .set("gsi1pk", ProcessItems.listing(definition).get("gsi1pk"))
        .set("gsi1sk", ProcessItems.listing(definition).get("gsi1sk"))
        .set(ProcessItems.REVISION, Attributes.number(next.value()))
        .set(ProcessItems.UPDATED_AT, Attributes.instant(at))
        .require(ProcessItems.REVISION,
            Attributes.number(read.definition().revision().value()));
    if (definition.description() == null) {
      changes.remove("description");
    } else {
      changes.set("description", Attributes.text(definition.description()));
    }
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactWriteItem.builder().update(changes.toUpdate(table,
        ProcessTable.definitionKey(read.workspace(), read.id()))).build());
    if (!read.definition().nameKey().equals(definition.nameKey())) {
      actions.add(ProcessTable.putAbsent(table,
          ProcessItems.reservation(definition)));
      actions.add(TransactWriteItem.builder()
          .delete(delete -> delete.tableName(table)
              .key(ProcessTable.keyOf(
                  ProcessTable.nameReservation(read.workspace(),
                      read.definition().nameKey()),
                  ProcessTable.NAME_SORT_KEY)))
          .build());
    }
    return actions;
  }

  private Throwable refuseCreation(
      TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, NAME_ACTION)
        ? ProcessError.nameTaken(NAME_TAKEN)
        : ProcessError.conflict(EXISTS);
  }

  private Throwable refuseEdit(
      TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, NAME_ACTION)
        ? ProcessError.nameTaken(NAME_TAKEN)
        : ProcessError.preconditionFailed(CHANGED);
  }

  private static ProcessSummary revised(ProcessSummary summary,
      Revision revision) {
    return new ProcessSummary(
        revisedDefinition(summary.definition(), revision),
        summary.draftRevision(), summary.updatedAt());
  }

  private static ProcessDefinition revisedDefinition(
      ProcessDefinition definition, Revision revision) {
    return new ProcessDefinition(definition.id(), definition.workspace(),
        definition.name(), definition.description(), definition.archived(),
        definition.draftRevision(), definition.latestVersion(), revision);
  }
}
