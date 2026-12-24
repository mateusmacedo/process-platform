package dev.processplatform.outbox;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResultEntry;

/**
 * Publica um evento pendente da outbox no barramento de domínio (ADR 0040):
 * confere a mensagem contra o esquema do tipo, quando ele existe, faz o
 * {@code PutEvents} com o tipo no {@code detail-type} e o envelope com o corpo
 * como objeto no {@code detail}, e marca o item como enviado, tirando as
 * chaves do {@code gsi3}.
 *
 * <p>
 * NOTE: a mensagem que o esquema recusa (ou o item malformado) não vai para o
 * barramento: o item sai do índice com {@code rejectedAt} e
 * {@code rejection}, o registro do que reprocessar, porque tentar de novo não
 * a conserta. A falha do barramento ou da tabela sobe, para quem chamou
 * tentar de novo; o consumidor descarta a repetição pelo {@code eventId}.
 */
public class OutboxPublisher {

  static final String SOURCE_PREFIX = "dev.processplatform.";
  static final String REJECTED_AT = "rejectedAt";
  static final String REJECTION = "rejection";
  private static final String MALFORMED = "malformed outbox item";
  private static final String NOT_AN_OBJECT = "body is not a JSON object";
  private static final String STILL_PENDING = "attribute_exists(#pending)";
  private static final Logger LOG = Logger.getLogger(OutboxPublisher.class);

  private final DynamoDbAsyncClient dynamo;
  private final EventBridgeAsyncClient events;
  private final OutboxSettings settings;
  private final ContractSchemas schemas;
  private final Clock clock;

  public OutboxPublisher(DynamoDbAsyncClient dynamo,
      EventBridgeAsyncClient events, OutboxSettings settings, Clock clock) {
    this.dynamo = Objects.requireNonNull(dynamo, "dynamo");
    this.events = Objects.requireNonNull(events, "events");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.schemas = new ContractSchemas();
  }

  /** O span da publicação do item, com link para quem gravou o fato. */
  public MessageSpan spanOf(Map<String, AttributeValue> item) {
    return MessageSpan.publish(OutboxItem.typeOf(item),
        OutboxItem.traceparentOf(item), settings.messages());
  }

  /** Publica o evento do item pendente, lido do stream ou do índice. */
  public Uni<Publication> publish(Map<String, AttributeValue> item) {
    Map<String, AttributeValue> key = ItemAttributes.keyOf(item);
    Optional<OutboxEvent> event = OutboxItem.eventOf(item);
    if (event.isEmpty()) {
      return reject(key, "unknown", "unknown", List.of(MALFORMED));
    }
    return publishEvent(key, event.get(), OutboxItem.traceparentOf(item));
  }

  private Uni<Publication> publishEvent(Map<String, AttributeValue> key,
      OutboxEvent event, Optional<String> traceparent) {
    Optional<ObjectNode> message = event.message();
    if (message.isEmpty()) {
      return reject(key, event.eventId(), event.type(),
          List.of(NOT_AN_OBJECT));
    }
    List<String> refusals = refusalsOf(event.type(), message.get());
    if (!refusals.isEmpty()) {
      return reject(key, event.eventId(), event.type(), refusals);
    }
    traceparent.filter(TraceParent::isValid)
        .ifPresent(value -> message.get().put(TraceParent.FIELD, value));
    return put(event, message.get())
        .flatMap(sent -> settle(key, sentUpdate(key)))
        .replaceWith(Publication.PUBLISHED);
  }

  /**
   * WHY: o comando interno do serviço vai pelo barramento sem esquema no
   * {@code contracts} (ADR 0040); só o tipo com esquema é conferido.
   */
  private List<String> refusalsOf(String type, ObjectNode message) {
    if (!ContractSchemas.exists(type)) {
      return List.of();
    }
    return schemas.refusals(type, message);
  }

  private Uni<PutEventsResponse> put(OutboxEvent event, ObjectNode message) {
    PutEventsRequestEntry entry = PutEventsRequestEntry.builder()
        .eventBusName(settings.busArn())
        .source(SOURCE_PREFIX + event.origin()).detailType(event.type())
        .detail(message.toString()).build();
    PutEventsRequest request = PutEventsRequest.builder().entries(entry)
        .build();
    return Uni.createFrom().completionStage(() -> events.putEvents(request))
        .invoke(response -> requireAccepted(response, event));
  }

  private static void requireAccepted(PutEventsResponse response,
      OutboxEvent event) {
    Integer failed = response.failedEntryCount();
    if (failed == null || failed == 0) {
      return;
    }
    PutEventsResultEntry refused = response.entries().get(0);
    throw new IllegalStateException("O barramento recusou o evento "
        + event.eventId() + " (" + event.type() + "): "
        + refused.errorCode() + " " + refused.errorMessage());
  }

  private Uni<Publication> reject(Map<String, AttributeValue> key,
      String eventId, String type, List<String> reasons) {
    String rejection = String.join("; ", reasons);
    LOG.errorf("Outbox event rejected and not published eventId=%s type=%s"
        + " reasons=%s", eventId, type, rejection);
    return settle(key, rejectedUpdate(key, rejection))
        .replaceWith(Publication.REJECTED);
  }

  private UpdateItemRequest sentUpdate(Map<String, AttributeValue> key) {
    return UpdateItemRequest.builder().tableName(settings.tableName())
        .key(key).updateExpression("REMOVE #pending, #pendingSort")
        .conditionExpression(STILL_PENDING)
        .expressionAttributeNames(pendingNames()).build();
  }

  private UpdateItemRequest rejectedUpdate(Map<String, AttributeValue> key,
      String rejection) {
    Map<String, String> names = new HashMap<>(pendingNames());
    names.put("#rejectedAt", REJECTED_AT);
    names.put("#rejection", REJECTION);
    return UpdateItemRequest.builder().tableName(settings.tableName())
        .key(key)
        .updateExpression("REMOVE #pending, #pendingSort"
            + " SET #rejectedAt = :rejectedAt, #rejection = :rejection")
        .conditionExpression(STILL_PENDING).expressionAttributeNames(names)
        .expressionAttributeValues(Map.of(":rejectedAt",
            ItemAttributes.text(clock.instant().toString()), ":rejection",
            ItemAttributes.text(rejection)))
        .build();
  }

  private static Map<String, String> pendingNames() {
    return Map.of("#pending", OutboxItem.PENDING_PARTITION, "#pendingSort",
        OutboxItem.PENDING_SORT);
  }

  /**
   * WHY: a condição recusada quer dizer que o outro caminho (o publicador do
   * stream ou a varredura) já marcou o item, ou que o TTL o apagou; sem a
   * condição, o {@code UpdateItem} recriaria o item apagado só com a chave.
   */
  private Uni<Void> settle(Map<String, AttributeValue> key,
      UpdateItemRequest update) {
    return Uni.createFrom().completionStage(() -> dynamo.updateItem(update))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(settled -> {
          LOG.debugf("Outbox item already settled pk=%s",
              key.get(ItemAttributes.PARTITION_KEY).s());
          return null;
        });
  }
}
