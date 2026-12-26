package dev.processplatform.outbox;

import static dev.processplatform.outbox.ItemAttributes.number;
import static dev.processplatform.outbox.ItemAttributes.text;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o item da outbox, a mesma forma nas três tabelas: o envelope do ADR
 * 0032 em {@code WS#<ws>#OUTBOX#<eventId>} / {@code EVENT}, fora da partição
 * do agregado, com a expiração que o TTL lê e as chaves do registro de
 * mudanças do workspace ({@link ChangeLog}, ADR 0045). A mensagem que espera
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
  private static final String EVENT_ID = "eventId";
  private static final String TYPE = "type";
  private static final String WORKSPACE_ID = "workspaceId";
  private static final String AGGREGATE_ID = "aggregateId";
  private static final String AGGREGATE_VERSION = "aggregateVersion";
  private static final String ACTOR = "actor";
  private static final String CORRELATION_ID = "correlationId";
  private static final String CAUSATION_ID = "causationId";
  private static final String ORIGIN = "origin";
  private static final String OCCURRED_AT = "occurredAt";
  private static final String BODY = "body";
  private static final String CHAIN_DEPTH = "chainDepth";
  private static final String AUTOMATION_ID = "automationId";
  private static final List<String> TEXTS = List.of(EVENT_ID, TYPE,
      WORKSPACE_ID, AGGREGATE_ID, ACTOR, CORRELATION_ID, CAUSATION_ID, ORIGIN,
      OCCURRED_AT, BODY);

  private OutboxItem() {
  }

  public static String partition(String workspaceId, String eventId) {
    return "WS#" + workspaceId + PARTITION_MARK + eventId;
  }

  static String pendingPartition(String workspaceId) {
    return "WS#" + workspaceId + "#OUTBOX";
  }

  /**
   * O item do evento, com as chaves no workspace da porta que grava e o que o
   * fato mudou ({@code change}); as chaves do {@code gsi3} entram só quando o
   * tipo é publicado.
   */
  public static Map<String, AttributeValue> of(String workspaceId,
      OutboxEvent event, Instant recordedAt, Instant expiresAt,
      Messages messages, ChangeLog.Entry change) {
    Map<String, AttributeValue> item = new HashMap<>(ItemAttributes
        .keyOf(partition(workspaceId, event.eventId()), SORT_KEY));
    if (messages.published(event.type())) {
      item.put(PENDING_PARTITION, text(pendingPartition(workspaceId)));
      item.put(PENDING_SORT, text(ItemAttributes.sortable(recordedAt)
          + SEPARATOR + event.eventId()));
    }
    item.put(EVENT_ID, text(event.eventId()));
    item.put(TYPE, text(event.type()));
    item.put(WORKSPACE_ID, text(event.workspaceId()));
    item.put(AGGREGATE_ID, text(event.aggregateId()));
    item.put(AGGREGATE_VERSION, number(event.aggregateVersion()));
    item.put(ACTOR, text(event.actor()));
    item.put(CORRELATION_ID, text(event.correlationId()));
    item.put(CAUSATION_ID, text(event.causationId()));
    item.put(ORIGIN, text(event.origin()));
    item.put(OCCURRED_AT, text(event.occurredAt()));
    item.put(BODY, text(event.body()));
    item.put(CHAIN_DEPTH, number(event.chainDepth()));
    if (event.automationId() != null) {
      item.put(AUTOMATION_ID, text(event.automationId()));
    }
    item.put(EXPIRES_AT, ItemAttributes.epochSeconds(expiresAt));
    TraceParent.current().ifPresent(
        traceparent -> item.put(TraceParent.FIELD, text(traceparent)));
    ChangeLog.write(item, workspaceId, event, recordedAt, change);
    return item;
  }

  /**
   * As chaves de correlação do evento gravado: o workspace, a correlação e o
   * que o corpo cita; o corpo ilegível só fica de fora.
   */
  static Map<String, String> logFieldsOf(Map<String, AttributeValue> item,
      ObjectMapper json) {
    JsonNode body;
    try {
      body = json.readTree(stringOf(item, BODY));
    } catch (JsonProcessingException unreadable) {
      body = json.createObjectNode();
    }
    return LogContext.ofMessage(stringOf(item, WORKSPACE_ID),
        stringOf(item, CORRELATION_ID), body);
  }

  static String typeOf(Map<String, AttributeValue> item) {
    return stringOf(item, TYPE);
  }

  /** O {@code traceparent} de quem gravou o item, quando havia trace. */
  static Optional<String> traceparentOf(Map<String, AttributeValue> item) {
    return textOf(item, TraceParent.FIELD);
  }

  private static String stringOf(Map<String, AttributeValue> item,
      String attribute) {
    AttributeValue value = item.get(attribute);
    if (value == null || value.s() == null) {
      return "";
    }
    return value.s();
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
    Optional<Integer> chainDepth = chainDepthOf(item);
    if (version.isEmpty() || chainDepth.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.of(new OutboxEvent(texts.get(EVENT_ID),
          texts.get(TYPE), texts.get(WORKSPACE_ID), texts.get(AGGREGATE_ID),
          version.get(), texts.get(ACTOR), texts.get(CORRELATION_ID),
          texts.get(CAUSATION_ID), texts.get(ORIGIN),
          texts.get(OCCURRED_AT), texts.get(BODY), chainDepth.get(),
          automationOf(item)));
    } catch (IllegalArgumentException inconsistent) {
      return Optional.empty();
    }
  }

  /** Itens gravados antes da cadeia de automações valem profundidade 0. */
  private static Optional<Integer> chainDepthOf(
      Map<String, AttributeValue> item) {
    Optional<String> stored = numberOf(item, CHAIN_DEPTH);
    if (stored.isEmpty()) {
      return Optional.of(0);
    }
    try {
      return Optional.of(Integer.parseInt(stored.get()));
    } catch (NumberFormatException notAWholeNumber) {
      return Optional.empty();
    }
  }

  /**
   * WHY: o texto em branco segue como está, para o {@link OutboxEvent} recusar
   * o item. Lido como ausente, a cadeia de uma automação viraria outra.
   */
  private static String automationOf(Map<String, AttributeValue> item) {
    return textOf(item, AUTOMATION_ID).orElse(null);
  }

  private static Optional<Long> versionOf(Map<String, AttributeValue> item) {
    Optional<String> stored = numberOf(item, AGGREGATE_VERSION);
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
