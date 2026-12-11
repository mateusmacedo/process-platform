package dev.playground.outbox;

import static dev.playground.outbox.ItemAttributes.number;
import static dev.playground.outbox.ItemAttributes.text;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o item da outbox, a mesma forma nas três tabelas: o envelope do ADR
 * 0032 em {@code WS#<ws>#OUTBOX#<eventId>} / {@code EVENT}, fora da partição
 * do agregado, com a expiração que o TTL lê. A mensagem que espera
 * publicação ({@link Messages}) leva também as chaves do índice esparso
 * {@code gsi3}, {@code WS#<ws>#OUTBOX} e {@code <gravadoEm>#<eventId>}, que o
 * publicador tira ao marcar o envio.
 */
public final class OutboxItem {

  public static final String SORT_KEY = "EVENT";
  public static final String PENDING_INDEX = "gsi3";
  public static final String PENDING_PARTITION = "gsi3pk";
  public static final String PENDING_SORT = "gsi3sk";
  public static final String EXPIRES_AT = "expiresAt";
  static final String PARTITION_MARK = "#OUTBOX#";
  private static final String SEPARATOR = "#";
  private static final List<String> TEXTS = List.of("eventId", "type",
      "workspaceId", "aggregateId", "actor", "correlationId", "causationId",
      "origin", "occurredAt", "body");

  private OutboxItem() {
  }

  public static String partition(String workspaceId, String eventId) {
    return "WS#" + workspaceId + PARTITION_MARK + eventId;
  }

  static String pendingPartition(String workspaceId) {
    return "WS#" + workspaceId + "#OUTBOX";
  }

  /**
   * O item do evento, com as chaves no workspace da porta que grava; as
   * chaves do {@code gsi3} entram só quando o tipo é publicado.
   */
  public static Map<String, AttributeValue> of(String workspaceId,
      OutboxEvent event, Instant recordedAt, Instant expiresAt,
      Messages messages) {
    Map<String, AttributeValue> item = new HashMap<>(ItemAttributes
        .keyOf(partition(workspaceId, event.eventId()), SORT_KEY));
    if (messages.published(event.type())) {
      item.put(PENDING_PARTITION, text(pendingPartition(workspaceId)));
      item.put(PENDING_SORT, text(ItemAttributes.sortable(recordedAt)
          + SEPARATOR + event.eventId()));
    }
    item.put("eventId", text(event.eventId()));
    item.put("type", text(event.type()));
    item.put("workspaceId", text(event.workspaceId()));
    item.put("aggregateId", text(event.aggregateId()));
    item.put("aggregateVersion", number(event.aggregateVersion()));
    item.put("actor", text(event.actor()));
    item.put("correlationId", text(event.correlationId()));
    item.put("causationId", text(event.causationId()));
    item.put("origin", text(event.origin()));
    item.put("occurredAt", text(event.occurredAt()));
    item.put("body", text(event.body()));
    item.put(EXPIRES_AT, ItemAttributes.epochSeconds(expiresAt));
    return item;
  }

  /** Se o item é um evento da outbox que ainda espera publicação. */
  public static boolean isPending(Map<String, AttributeValue> item) {
    return isOutbox(item) && textOf(item, PENDING_PARTITION).isPresent();
  }

  static boolean isOutbox(Map<String, AttributeValue> item) {
    boolean eventSort = textOf(item, ItemAttributes.SORT_KEY)
        .filter(SORT_KEY::equals).isPresent();
    boolean outboxPartition = textOf(item, ItemAttributes.PARTITION_KEY)
        .filter(partition -> partition.contains(PARTITION_MARK)).isPresent();
    return eventSort && outboxPartition;
  }

  /** O envelope gravado, vazio quando falta um atributo ou o número não lê. */
  public static Optional<OutboxEvent> eventOf(
      Map<String, AttributeValue> item) {
    Map<String, String> texts = new HashMap<>();
    for (String attribute : TEXTS) {
      Optional<String> value = textOf(item, attribute)
          .filter(text -> !text.isBlank());
      if (value.isEmpty()) {
        return Optional.empty();
      }
      texts.put(attribute, value.get());
    }
    Optional<Long> version = versionOf(item);
    if (version.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(new OutboxEvent(texts.get("eventId"),
        texts.get("type"), texts.get("workspaceId"), texts.get("aggregateId"),
        version.get(), texts.get("actor"), texts.get("correlationId"),
        texts.get("causationId"), texts.get("origin"),
        texts.get("occurredAt"), texts.get("body")));
  }

  private static Optional<Long> versionOf(Map<String, AttributeValue> item) {
    Optional<String> stored = numberOf(item, "aggregateVersion");
    if (stored.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.of(Long.parseLong(stored.get()));
    } catch (NumberFormatException notAWholeNumber) {
      return Optional.empty();
    }
  }

  private static Optional<String> textOf(Map<String, AttributeValue> item,
      String attribute) {
    AttributeValue value = item.get(attribute);
    if (value == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(value.s());
  }

  private static Optional<String> numberOf(Map<String, AttributeValue> item,
      String attribute) {
    AttributeValue value = item.get(attribute);
    if (value == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(value.n());
  }
}
