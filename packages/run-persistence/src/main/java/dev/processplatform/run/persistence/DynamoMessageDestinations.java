package dev.processplatform.run.persistence;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * A espera escolhida para cada mensagem, um item em
 * {@code WS#<ws>#MESSAGE#<messageId>} / {@code DESTINATION}, que só a primeira
 * entrega grava.
 *
 * <p>
 * NOTE: vence pelo TTL no prazo do recibo das mensagens
 * ({@link CommandRecords#RECEIPT_LIFETIME}), que cobre a volta da DLQ.
 */
@ApplicationScoped
public class DynamoMessageDestinations implements MessageDestinations {

  static final String SORT_KEY = "DESTINATION";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  public DynamoMessageDestinations(DynamoDbAsyncClient dynamo,
      TableName tableName, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.clock = clock;
  }

  @Override
  public Uni<Optional<MessageTarget>> of(WorkspaceId workspace,
      String messageId) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(keyOf(workspace, messageId)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(MessageSubscriptionItems.targetOf(response.item()))
            : Optional.empty());
  }

  @Override
  public Uni<MessageTarget> settle(WorkspaceId workspace, String messageId,
      MessageTarget chosen) {
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(itemOf(workspace, messageId, chosen))
        .conditionExpression("attribute_not_exists(pk)").build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(chosen)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithUni(() -> of(workspace, messageId)
            .map(settled -> settled.orElse(chosen)));
  }

  @Override
  public Uni<Void> release(WorkspaceId workspace, String messageId,
      MessageTarget refused) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(keyOf(workspace, messageId))
        .conditionExpression("runId = :run AND activationId = :activation")
        .expressionAttributeValues(
            Map.of(":run", RunTable.text(refused.run().value()),
                ":activation", RunTable.text(refused.activation().value())))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .recoverWithNull();
  }

  private Map<String, AttributeValue> itemOf(WorkspaceId workspace,
      String messageId, MessageTarget chosen) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(workspace, messageId));
    item.putAll(MessageSubscriptionItems.attributesOf(chosen));
    item.put(IdempotencyRecord.EXPIRES_AT, RunTable.number(clock.instant()
        .plus(CommandRecords.RECEIPT_LIFETIME).getEpochSecond()));
    return item;
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      String messageId) {
    return RunTable.keyOf(RunTable.messageDestination(workspace, messageId),
        SORT_KEY);
  }
}
