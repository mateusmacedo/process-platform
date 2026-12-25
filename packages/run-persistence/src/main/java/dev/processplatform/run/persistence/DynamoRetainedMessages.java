package dev.processplatform.run.persistence;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * As mensagens guardadas, um item {@code <messageId>} na partição
 * {@code WS#<ws>#RETAINED#<nome>}. O índice esparso {@code gsi4} as lista pelo
 * vencimento, de todos os workspaces, na partição única
 * {@code MESSAGES#RETAINED}, para a rodada que registra a que venceu.
 *
 * <p>
 * WHY: quem apaga a vencida é essa rodada, que a registra; o TTL da tabela
 * apagaria em silêncio, e por isso só vence {@link #SAFETY_MARGIN} depois, como
 * rede de segurança.
 */
@ApplicationScoped
public class DynamoRetainedMessages implements RetainedMessages {

  /** Quantas vencidas uma rodada lê. */
  static final int ROUND_LIMIT = 200;
  static final Duration SAFETY_MARGIN = Duration.ofDays(7);
  static final String EXPIRY_INDEX = "gsi4";
  static final String EXPIRY_PARTITION = "MESSAGES#RETAINED";

  private static final String EXPIRY_PARTITION_KEY = "gsi4pk";
  private static final String EXPIRY_SORT_KEY = "gsi4sk";
  private static final String WORKSPACE = "workspaceId";
  private static final String MESSAGE_NAME = "messageName";
  private static final String MESSAGE_ID = "messageId";
  private static final String DELIVERY_ID = "deliveryId";
  private static final String SOURCE_RUN = "sourceRunId";
  private static final String VALUES = "values";
  private static final String ARRIVED_AT = "arrivedAt";
  private static final String RETAINED_UNTIL = "retainedUntil";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final PartitionReader partitions;

  public DynamoRetainedMessages(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.partitions = new PartitionReader(dynamo, tableName);
  }

  @Override
  public Uni<RetainedMessage> hold(RetainedMessage message) {
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(itemOf(message))
        .conditionExpression("attribute_not_exists(pk)").build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(message)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithUni(() -> find(message)
            .map(known -> known.orElse(message)));
  }

  private Uni<Optional<RetainedMessage>> find(RetainedMessage message) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(keyOf(message.workspace(), message.messageName(),
            message.messageId()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(messageOf(response.item()))
            : Optional.empty());
  }

  /**
   * NOTE: a partição tem as guardadas de um nome só, e o casamento pelas chaves
   * precisa ler todas; por isso a ordem de chegada é posta depois da leitura.
   */
  @Override
  public Uni<List<RetainedMessage>> named(WorkspaceId workspace,
      String messageName) {
    return partitions.itemsIn(RunTable.retained(workspace, messageName))
        .map(items -> items.stream().map(DynamoRetainedMessages::messageOf)
            .sorted(Comparator.comparing(RetainedMessage::arrivedAt))
            .toList());
  }

  @Override
  public Uni<Boolean> remove(WorkspaceId workspace, String messageName,
      String messageId) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(keyOf(workspace, messageName, messageId))
        .conditionExpression("attribute_exists(pk)").build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWith(true).onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(false);
  }

  /** NOTE: a leitura do índice é eventual; a que faltar vem na seguinte. */
  @Override
  public Uni<List<RetainedMessage>> expired(Instant now) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .indexName(EXPIRY_INDEX)
        .keyConditionExpression(EXPIRY_PARTITION_KEY + " = :pk AND "
            + EXPIRY_SORT_KEY + " <= :now")
        .expressionAttributeValues(
            Map.of(":pk", RunTable.text(EXPIRY_PARTITION), ":now",
                RunTable.text(RunTable.sortable(now))))
        .limit(ROUND_LIMIT).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .map(response -> response.items().stream()
            .map(DynamoRetainedMessages::messageOf).toList());
  }

  private static Map<String, AttributeValue> itemOf(RetainedMessage message) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(message.workspace(), message.messageName(),
            message.messageId()));
    item.put(EXPIRY_PARTITION_KEY, RunTable.text(EXPIRY_PARTITION));
    item.put(EXPIRY_SORT_KEY,
        RunTable.text(RunTable.sortable(message.expiresAt())));
    item.put(WORKSPACE, RunTable.text(message.workspace().value()));
    item.put(MESSAGE_NAME, RunTable.text(message.messageName()));
    item.put(MESSAGE_ID, RunTable.text(message.messageId()));
    item.put(DELIVERY_ID, RunTable.text(message.deliveryId()));
    message.source().ifPresent(
        source -> item.put(SOURCE_RUN, RunTable.text(source.value())));
    item.put(VALUES, RunTable.text(JsonText.write(message.values())));
    item.put(ARRIVED_AT, RunTable.text(message.arrivedAt().toString()));
    item.put(RETAINED_UNTIL, RunTable.text(message.expiresAt().toString()));
    item.put(IdempotencyRecord.EXPIRES_AT, RunTable.number(
        message.expiresAt().plus(SAFETY_MARGIN).getEpochSecond()));
    return item;
  }

  private static RetainedMessage messageOf(
      Map<String, AttributeValue> item) {
    return new RetainedMessage(new WorkspaceId(item.get(WORKSPACE).s()),
        item.get(MESSAGE_NAME).s(), item.get(MESSAGE_ID).s(),
        item.get(DELIVERY_ID).s(),
        Optional.ofNullable(item.get(SOURCE_RUN)).map(AttributeValue::s)
            .map(RunId::new),
        JsonText.readObject(item.get(VALUES).s()),
        Instant.parse(item.get(ARRIVED_AT).s()),
        Instant.parse(item.get(RETAINED_UNTIL).s()));
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      String messageName, String messageId) {
    return RunTable.keyOf(RunTable.retained(workspace, messageName),
        messageId);
  }
}
