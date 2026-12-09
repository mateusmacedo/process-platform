package dev.playground.process.adapters.out.persistence;

import dev.playground.process.core.ProcessError;
import dev.playground.process.core.domain.model.CommandContext;
import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.ProcessDefinition;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessSummary;
import dev.playground.process.core.domain.model.ProcessVersion;
import dev.playground.process.core.domain.model.StoredVersion;
import dev.playground.process.core.domain.model.VersionState;
import dev.playground.process.core.domain.model.VersionSummary;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.DraftDocuments;
import dev.playground.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: a publicação é uma transação (ADR 0039): o número da última versão
 * na definição (só avança se ainda for o lido e o rascunho corrente ainda for
 * a revisão que vira versão), a versão, a marca da revisão publicada (a mesma
 * revisão nunca vira duas versões) e o recibo da chave. O grafo da versão é o
 * objeto imutável da revisão de origem, lido do bucket.
 */
@ApplicationScoped
public class DynamoVersions implements Versions {

  private static final int PUBLISHED_ACTION = 2;
  private static final String CHANGED = "O processo mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String ALREADY_PUBLISHED = "Esta revisão já foi"
      + " publicada.";
  private static final String MISSING = "Versão não encontrada.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoTransactions transactions;
  private final DraftDocuments documents;
  private final Clock clock;

  DynamoVersions(DynamoDbAsyncClient dynamo, TableName table,
      DynamoTransactions transactions, DraftDocuments documents,
      Clock clock) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.transactions = transactions;
    this.documents = documents;
    this.clock = clock;
  }

  @Override
  public Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id,
      int number) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.keyOf(ProcessTable.partition(workspace, id),
            ProcessTable.version(number)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .flatMap(response -> response.hasItem()
            ? load(workspace, id, response.item())
            : Uni.createFrom().nullItem());
  }

  @Override
  public Uni<List<VersionSummary>> list(WorkspaceId workspace,
      ProcessId id) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(":pk",
            Attributes.text(ProcessTable.partition(workspace, id)), ":prefix",
            Attributes.text(ProcessTable.VERSION_PREFIX)))
        .scanIndexForward(false).consistentRead(true).build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        VersionItems::summary);
  }

  @Override
  public Uni<VersionSummary> publish(ProcessSummary read,
      ProcessDefinition.Published published, DraftRevisionId source,
      CommandContext context) {
    WorkspaceId workspace = read.workspace();
    ProcessVersion version = published.version();
    Map<String, AttributeValue> versionItem = VersionItems.version(workspace,
        read.id(), version, source);
    Changes pointer = new Changes()
        .set(ProcessItems.LATEST_VERSION, Attributes.number(version.number()))
        .set(ProcessItems.UPDATED_AT, Attributes.instant(version.publishedAt()))
        .require(ProcessItems.LATEST_VERSION,
            Attributes.number(read.definition().latestVersion()))
        .require(ProcessItems.DRAFT_ID, Attributes.text(source.value()));
    List<TransactWriteItem> actions = List.of(
        TransactWriteItem.builder().update(pointer.toUpdate(table,
            ProcessTable.definitionKey(workspace, read.id()))).build(),
        ProcessTable.putAbsent(table, versionItem),
        ProcessTable.putAbsent(table, VersionItems.publishedMark(workspace,
            read.id(), source, version.number())));
    TransactWriteItem receipt = ReceiptItems.write(table, workspace, context,
        versionItem, clock.instant());
    return transactions
        .writeWithReceipt(actions, receipt, workspace, context,
            this::refusePublication)
        .map(winner -> winner == null
            ? VersionItems.summary(versionItem)
            : winner.result(VersionSummary.class));
  }

  @Override
  public Uni<Void> deactivate(WorkspaceId workspace, ProcessId id,
      int number) {
    Changes changes = new Changes()
        .set(VersionItems.STATE,
            Attributes.text(VersionState.DEACTIVATED.value()))
        .requireExisting();
    return Uni.createFrom()
        .completionStage(() -> dynamo.updateItem(changes.toRequest(table,
            ProcessTable.keyOf(ProcessTable.partition(workspace, id),
                ProcessTable.version(number)))))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> ProcessError.notFound(MISSING));
  }

  private Uni<StoredVersion> load(WorkspaceId workspace, ProcessId id,
      Map<String, AttributeValue> item) {
    DraftRevisionId source = VersionItems.source(item);
    return documents.find(workspace, id, source)
        .map(document -> new StoredVersion(
            VersionItems.version(item, document.graph()), source,
            document.json()));
  }

  private Throwable refusePublication(TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, PUBLISHED_ACTION)
        ? ProcessError.revisionAlreadyPublished(ALREADY_PUBLISHED)
        : ProcessError.preconditionFailed(CHANGED);
  }
}
