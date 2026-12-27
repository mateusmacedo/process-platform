package dev.processplatform.run.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartOccurrences;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * As ocorrências dos Inícios, um item {@code <quadro>#<vínculo>#<nó>} em
 * {@code WS#<ws>#OCCURRENCE#<causa>}, gravado na mesma transação que o pedido do
 * cartão na outbox e que a reserva de cada chave de correlação, um item
 * {@code <chave>#<resumo do valor>} em {@code WS#<ws>#CORRELATION#<processo>}.
 *
 * <p>
 * NOTE: a ocorrência vence pelo TTL depois de {@link #REMEMBERED_FOR}. A reserva
 * não vence: a execução dela pode ficar aberta por mais tempo que isso, e quem
 * precisa da chave a solta quando a execução acaba.
 */
@ApplicationScoped
public class DynamoStartOccurrences implements StartOccurrences {

  static final String CARD_REQUESTED = "card.start-requested.v1";

  /** Por quanto tempo a mensagem que volta da DLQ ainda acha a ocorrência. */
  public static final Duration REMEMBERED_FOR = CommandRecords.RECEIPT_LIFETIME;

  private static final String OCCURRENCE = "occurrenceId";
  private static final String RUN = "runId";
  private static final String OCCURRED_AT = "occurredAt";
  private static final String KEY_NAME = "keyName";
  private static final String HELD_SINCE = "heldSince";
  private static final String DISPUTED = "Outra ocorrência disputava a mesma"
      + " chave. Tente de novo.";
  private static final int OCCURRENCE_ACTION = 0;
  private static final int COMMAND_ACTION = 1;
  private static final int FIRST_KEY_ACTION = 2;

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final PartitionReader partitions;
  private final Clock clock;

  public DynamoStartOccurrences(DynamoDbAsyncClient dynamo,
      TableName tableName, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.partitions = new PartitionReader(dynamo, tableName);
    this.clock = clock;
  }

  @Override
  public Uni<List<RecordedStart>> causedBy(WorkspaceId workspace,
      String cause) {
    return partitions.itemsIn(RunTable.startOccurrences(workspace, cause))
        .map(items -> items.stream().map(DynamoStartOccurrences::startOf)
            .toList());
  }

  @Override
  public Uni<Recording> register(StartOccurrence occurrence,
      String correlationId, List<StartKey> keys) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actionsOf(occurrence, correlationId, keys)).build();
    Uni<Recording> recorded = Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .replaceWith(new Recording.Recorded());
    return recorded.onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> refusalOf(failure, occurrence, keys));
  }

  private List<TransactWriteItem> actionsOf(StartOccurrence occurrence,
      String correlationId, List<StartKey> keys) {
    Instant now = clock.instant();
    WorkspaceId workspace = occurrence.binding().workspace();
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactionActions.putIfAbsent(table,
        occurrenceItem(occurrence, now)));
    actions.add(TransactionActions.putIfAbsent(table, OutboxItem
        .cardRequest(occurrence, bodyOf(occurrence), correlationId, now)));
    for (StartKey key : keys) {
      actions.add(TransactionActions.putIfAbsent(table,
          keyItem(workspace, key, occurrence.run(), now)));
    }
    return actions;
  }

  /**
   * WHY: a ocorrência é conferida antes das chaves: a repetida também acha as
   * próprias chaves reservadas, e isso não é a disputa de outra execução.
   */
  private Uni<Recording> refusalOf(TransactionCanceledException canceled,
      StartOccurrence occurrence, List<StartKey> keys) {
    if (TransactionActions.refusedAt(canceled, OCCURRENCE_ACTION)
        || TransactionActions.refusedAt(canceled, COMMAND_ACTION)) {
      return known(occurrence);
    }
    for (int index = 0; index < keys.size(); index++) {
      if (TransactionActions.refusedAt(canceled, FIRST_KEY_ACTION + index)) {
        return holderOf(occurrence.binding().workspace(), keys.get(index));
      }
    }
    return Uni.createFrom().failure(TransactionActions.disputed(canceled)
        ? RunError.conflict(DISPUTED)
        : canceled);
  }

  private Uni<Recording> known(StartOccurrence occurrence) {
    return find(RunTable.keyOf(
        RunTable.startOccurrences(occurrence.binding().workspace(),
            occurrence.cause()),
        sortKeyOf(occurrence)))
        .map(item -> new Recording.Known(startOf(item)));
  }

  private Uni<Recording> holderOf(WorkspaceId workspace, StartKey key) {
    return find(keyOf(workspace, key))
        .map(item -> new Recording.Held(new StartKeyHolder(key,
            new RunId(item.get(RUN).s()),
            Instant.parse(item.get(HELD_SINCE).s()))));
  }

  /** NOTE: o item que sumiu depois da recusa abre a vez: a gravação se repete. */
  private Uni<Map<String, AttributeValue>> find(
      Map<String, AttributeValue> key) {
    GetItemRequest request = GetItemRequest.builder().tableName(table).key(key)
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> Optional.of(response.item())
            .filter(item -> response.hasItem())
            .orElseThrow(() -> RunError.conflict(DISPUTED)));
  }

  @Override
  public Uni<Void> release(WorkspaceId workspace, StartKeyHolder holder) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(keyOf(workspace, holder.key())).conditionExpression("runId = :run")
        .expressionAttributeValues(
            Map.of(":run", RunTable.text(holder.run().value())))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  private static Map<String, AttributeValue> occurrenceItem(
      StartOccurrence occurrence, Instant now) {
    Map<String, AttributeValue> item = new HashMap<>(RunTable.keyOf(
        RunTable.startOccurrences(occurrence.binding().workspace(),
            occurrence.cause()),
        sortKeyOf(occurrence)));
    item.put(OCCURRENCE, RunTable.text(occurrence.id()));
    item.put(RUN, RunTable.text(occurrence.run().value()));
    item.put(OCCURRED_AT, RunTable.text(occurrence.at().toString()));
    item.put(IdempotencyRecord.EXPIRES_AT,
        RunTable.number(now.plus(REMEMBERED_FOR).getEpochSecond()));
    return item;
  }

  private static Map<String, AttributeValue> keyItem(WorkspaceId workspace,
      StartKey key, RunId run, Instant now) {
    Map<String, AttributeValue> item = new HashMap<>(keyOf(workspace, key));
    item.put(RUN, RunTable.text(run.value()));
    item.put(KEY_NAME, RunTable.text(key.name()));
    item.put(HELD_SINCE, RunTable.text(now.toString()));
    return item;
  }

  private static RecordedStart startOf(Map<String, AttributeValue> item) {
    return new RecordedStart(item.get(OCCURRENCE).s(),
        new RunId(item.get(RUN).s()), Instant.parse(item.get(OCCURRED_AT).s()));
  }

  private static String bodyOf(StartOccurrence occurrence) {
    StartBinding binding = occurrence.binding();
    ObjectNode body = JsonText.object().put(OCCURRENCE, occurrence.id())
        .put(RUN, occurrence.run().value())
        .put("boardId", binding.board().value())
        .put("bindingKey", binding.binding().key())
        .put("bindingVersion", binding.binding().version())
        .put("processId", binding.process().processId())
        .put("processVersion", binding.process().version())
        .put("title", occurrence.title());
    body.putObject("start").put("nodeId", occurrence.start().node())
        .put("kind", occurrence.start().trigger().value())
        .put("definitionId", occurrence.start().definition())
        .set("values", JsonText.tree(occurrence.values()));
    return JsonText.write(body);
  }

  private static String sortKeyOf(StartOccurrence occurrence) {
    return String.join(RunTable.SEPARATOR,
        occurrence.binding().board().value(),
        occurrence.binding().binding().key(), occurrence.start().node());
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      StartKey key) {
    return RunTable.keyOf(RunTable.startKeys(workspace, key.processId()),
        key.key() + RunTable.SEPARATOR + key.digest());
  }
}
