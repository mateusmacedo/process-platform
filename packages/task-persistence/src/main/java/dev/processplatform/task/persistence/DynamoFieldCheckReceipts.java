package dev.processplatform.task.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.task.core.application.service.CheckTaskField.Verdict;
import dev.processplatform.task.core.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.FieldCheckReceipts;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * Os recibos das conferências, na tabela das tarefas. O item guarda o resumo do
 * pedido, o veredito e a mensagem do desenho, e nunca o valor conferido.
 */
@ApplicationScoped
public class DynamoFieldCheckReceipts implements FieldCheckReceipts {

  private static final String SORT_KEY = "FIELD_CHECK";
  private static final String RESERVED = "reserved";
  private static final String CHECKED = "checked";
  private static final String VERDICT = "verdict";
  private static final String MESSAGE = "message";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  @Inject
  public DynamoFieldCheckReceipts(DynamoDbAsyncClient dynamo,
      TableName tableName, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.clock = clock;
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(key(scope)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            && !IdempotencyRecord.expired(response.item(), clock.instant())
                ? toReceipt(response.item())
                : null);
  }

  @Override
  public Uni<Boolean> reserve(ReceiptScope scope, String requestHash,
      Instant at) {
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(IdempotencyRecord.item(key(scope), requestHash, RESERVED,
            Map.of(), at.plus(RESERVATION_LIFETIME)))
        .conditionExpression(IdempotencyRecord.ABSENT_OR_EXPIRED)
        .expressionAttributeNames(IdempotencyRecord.conditionNames())
        .expressionAttributeValues(IdempotencyRecord.conditionValues(at))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(true).onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(false);
  }

  /**
   * WHY: se a reserva venceu e a chave passou a outro pedido, vale o recibo
   * dele; o veredito deste já foi obtido e volta a quem pediu.
   */
  @Override
  public Uni<Void> complete(NewReceipt receipt, Instant at) {
    Verdict verdict = (Verdict) receipt.result();
    Map<String, AttributeValue> image = new HashMap<>();
    image.put(VERDICT, TaskTable.text(verdict.result().name()));
    verdict.message()
        .ifPresent(message -> image.put(MESSAGE, TaskTable.text(message)));
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(IdempotencyRecord.item(key(receipt.scope()),
            receipt.requestHash(), CHECKED, image,
            at.plus(Receipts.DEFAULT_LIFETIME)))
        .conditionExpression("requestHash = :hash")
        .expressionAttributeValues(
            Map.of(":hash", TaskTable.text(receipt.requestHash())))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  @Override
  public Uni<Void> release(ReceiptScope scope, String requestHash) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(key(scope))
        .conditionExpression("requestHash = :hash AND #outcome = :reserved")
        .expressionAttributeNames(Map.of("#outcome", "outcome"))
        .expressionAttributeValues(
            Map.of(":hash", TaskTable.text(requestHash), ":reserved",
                TaskTable.text(RESERVED)))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  private static Map<String, AttributeValue> key(ReceiptScope scope) {
    int separator = scope.owner().indexOf('/');
    return TaskTable.keyOf(
        TaskTable.receipt(
            new WorkspaceId(scope.owner().substring(0, separator)),
            TaskTable.actor(scope.owner().substring(separator + 1)),
            new IdempotencyKey(scope.key().value())),
        SORT_KEY);
  }

  private static Receipt toReceipt(Map<String, AttributeValue> item) {
    String requestHash = IdempotencyRecord.requestHash(item);
    String outcome = IdempotencyRecord.outcome(item);
    if (RESERVED.equals(outcome)) {
      return new Receipt(requestHash, new InProgress());
    }
    if (!CHECKED.equals(outcome)) {
      throw new IllegalStateException(
          "tipo de recibo desconhecido no item gravado: " + outcome);
    }
    Map<String, AttributeValue> image = IdempotencyRecord.result(item);
    return new Receipt(requestHash, new Verdict(
        FieldVerdict.valueOf(image.get(VERDICT).s()),
        Optional.ofNullable(image.get(MESSAGE)).map(AttributeValue::s)));
  }
}
