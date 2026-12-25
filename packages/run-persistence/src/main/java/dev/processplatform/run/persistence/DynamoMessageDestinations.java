package dev.processplatform.run.persistence;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.RunId;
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
 * As esperas escolhidas para cada mensagem, um item em
 * {@code WS#<ws>#MESSAGE#<messageId>} / {@code DESTINATION}, com as que ainda
 * faltam ({@code pendingWaits}) e as que já a receberam
 * ({@code receivedWaits}), em texto JSON.
 *
 * <p>
 * NOTE: vence pelo TTL no prazo do recibo das mensagens
 * ({@link CommandRecords#RECEIPT_LIFETIME}), que cobre a volta da DLQ. As
 * esperas de uma mensagem cabem juntas no item, cujo teto é de 400 KB.
 *
 * <p>
 * WHY: o item inteiro é regravado, com a condição de não ter mudado desde a
 * leitura, porque a role do worker não tem a ação de atualizar parte dele; a
 * regravação que perde a corrida relê e tenta de novo.
 */
@ApplicationScoped
public class DynamoMessageDestinations implements MessageDestinations {

  static final String SORT_KEY = "DESTINATION";

  private static final String PENDING = "pendingWaits";
  private static final String RECEIVED = "receivedWaits";
  private static final String UNCHANGED = "pendingWaits = :pending"
      + " AND receivedWaits = :received";
  private static final int REREADS = 3;

  /** Uma espera, como fica gravada. */
  record TargetEntry(String run, String activation) {

    private static TargetEntry of(MessageTarget target) {
      return new TargetEntry(target.run().value(),
          target.activation().value());
    }

    private MessageTarget target() {
      return new MessageTarget(new RunId(run), new ActivationId(activation));
    }
  }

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
  public Uni<Optional<MessageDestination>> of(WorkspaceId workspace,
      String messageId) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(keyOf(workspace, messageId)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(destinationOf(response.item()))
            : Optional.empty());
  }

  @Override
  public Uni<MessageDestination> settle(WorkspaceId workspace,
      String messageId, List<MessageTarget> chosen) {
    MessageDestination destination = MessageDestination.to(chosen);
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(itemOf(workspace, messageId, destination))
        .conditionExpression("attribute_not_exists(pk)").build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(destination)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithUni(() -> of(workspace, messageId)
            .map(settled -> settled.orElse(destination)));
  }

  @Override
  public Uni<Void> answered(WorkspaceId workspace, String messageId,
      List<MessageTarget> accepted, List<MessageTarget> refused) {
    return of(workspace, messageId)
        .flatMap(found -> replace(workspace, messageId,
            found.orElseGet(MessageDestination::none), accepted, refused))
        .onFailure(ConditionalCheckFailedException.class).retry()
        .atMost(REREADS);
  }

  private Uni<Void> replace(WorkspaceId workspace, String messageId,
      MessageDestination before, List<MessageTarget> accepted,
      List<MessageTarget> refused) {
    MessageDestination after = before.answered(accepted, refused);
    if (after.equals(before)) {
      return Uni.createFrom().voidItem();
    }
    return after.isFree()
        ? delete(workspace, messageId, before)
        : rewrite(workspace, messageId, before, after);
  }

  private Uni<Void> delete(WorkspaceId workspace, String messageId,
      MessageDestination before) {
    DeleteItemRequest request = DeleteItemRequest.builder().tableName(table)
        .key(keyOf(workspace, messageId)).conditionExpression(UNCHANGED)
        .expressionAttributeValues(asRead(before)).build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .replaceWithVoid();
  }

  /** NOTE: sem o item, que venceu ou nunca existiu, não há o que comparar. */
  private Uni<Void> rewrite(WorkspaceId workspace, String messageId,
      MessageDestination before, MessageDestination after) {
    PutItemRequest.Builder request = PutItemRequest.builder().tableName(table)
        .item(itemOf(workspace, messageId, after));
    PutItemRequest conditional = before.isFree()
        ? request.conditionExpression("attribute_not_exists(pk)").build()
        : request.conditionExpression(UNCHANGED)
            .expressionAttributeValues(asRead(before)).build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(conditional))
        .replaceWithVoid();
  }

  private static Map<String, AttributeValue> asRead(
      MessageDestination before) {
    return Map.of(":pending", targets(before.pending()), ":received",
        targets(before.received()));
  }

  private Map<String, AttributeValue> itemOf(WorkspaceId workspace,
      String messageId, MessageDestination destination) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(workspace, messageId));
    item.put(PENDING, targets(destination.pending()));
    item.put(RECEIVED, targets(destination.received()));
    item.put(IdempotencyRecord.EXPIRES_AT, RunTable.number(clock.instant()
        .plus(CommandRecords.RECEIPT_LIFETIME).getEpochSecond()));
    return item;
  }

  private static MessageDestination destinationOf(
      Map<String, AttributeValue> item) {
    return new MessageDestination(targetsOf(item.get(PENDING)),
        targetsOf(item.get(RECEIVED)));
  }

  private static AttributeValue targets(List<MessageTarget> targets) {
    return RunTable.text(JsonText
        .write(targets.stream().map(TargetEntry::of).toList()));
  }

  private static List<MessageTarget> targetsOf(AttributeValue stored) {
    return Stream.of(JsonText.read(stored.s(), TargetEntry[].class))
        .map(TargetEntry::target).toList();
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      String messageId) {
    return RunTable.keyOf(RunTable.messageDestination(workspace, messageId),
        SORT_KEY);
  }
}
