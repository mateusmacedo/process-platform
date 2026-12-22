package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.persistence.IntegrationTable.PARTITION;
import static dev.processplatform.integration.persistence.IntegrationTable.SCHEDULE_PARTITION;
import static dev.processplatform.integration.persistence.IntegrationTable.SCHEDULE_SORT;
import static dev.processplatform.integration.persistence.IntegrationTable.SCHEDULE_VALUE;
import static dev.processplatform.integration.persistence.IntegrationTable.SORT;
import static dev.processplatform.integration.persistence.IntegrationTable.TTL;
import static dev.processplatform.integration.persistence.IntegrationTable.instant;
import static dev.processplatform.integration.persistence.IntegrationTable.number;
import static dev.processplatform.integration.persistence.IntegrationTable.text;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WebhookUrl;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O mapeamento entre os itens da tabela e os registros do núcleo. A leitura usa
 * os construtores canônicos: o que foi gravado já passou pela validação, e uma
 * regra de stage (http local) não pode recusar um item antigo ao ler.
 */
final class WebhookItems {

  private static final String WORKSPACE_ID = "workspaceId";
  private static final String CREATED_AT = "createdAt";
  private static final String LAST_STATUS_CODE = "lastStatusCode";
  private static final String NEXT_ATTEMPT_AT = "nextAttemptAt";

  static final String TYPE = "type";
  static final String SUBSCRIPTION_TYPE = "webhook-subscription";
  static final String DELIVERY_TYPE = "webhook-delivery";
  static final String RECEIPT_TYPE = "idempotency-receipt";

  private WebhookItems() {
  }

  static Map<String, AttributeValue> subscription(WebhookSubscription value) {
    WebhookDefinition definition = value.definition();
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(PARTITION, text(IntegrationTable.workspacePartition(
        value.workspace())));
    item.put(SORT, text(IntegrationTable.subscriptionSort(value.id())));
    item.put(TYPE, text(SUBSCRIPTION_TYPE));
    item.put("id", text(value.id().value()));
    item.put(WORKSPACE_ID, text(value.workspace().value()));
    item.put("name", text(definition.name()));
    item.put("url", text(definition.url().value()));
    item.put("events", AttributeValue.builder().ss(definition.events().stream()
        .map(WebhookEvent::value).toList()).build());
    item.put("enabled", AttributeValue.builder()
        .bool(definition.enabled()).build());
    item.put("secretRef", text(value.secretRef()));
    item.put("revision", number(value.revision()));
    item.put("removalPending", AttributeValue.builder()
        .bool(value.removalPending()).build());
    item.put("createdBy", text(value.createdBy().value()));
    item.put("updatedBy", text(value.updatedBy().value()));
    item.put(CREATED_AT, text(instant(value.createdAt())));
    item.put("updatedAt", text(instant(value.updatedAt())));
    return item;
  }

  static WebhookSubscription toSubscription(Map<String, AttributeValue> item) {
    EnumSet<WebhookEvent> events = EnumSet.noneOf(WebhookEvent.class);
    for (String value : item.get("events").ss()) {
      events.add(WebhookEvent.of(value).orElseThrow());
    }
    WebhookDefinition definition = new WebhookDefinition(
        item.get("name").s(), new WebhookUrl(item.get("url").s()), events,
        item.get("enabled").bool());
    return new WebhookSubscription(new WebhookId(item.get("id").s()),
        new WorkspaceId(item.get(WORKSPACE_ID).s()), definition,
        item.get("secretRef").s(),
        Long.parseLong(item.get("revision").n()),
        item.get("removalPending").bool(),
        new PersonId(item.get("createdBy").s()),
        new PersonId(item.get("updatedBy").s()),
        Instant.parse(item.get(CREATED_AT).s()),
        Instant.parse(item.get("updatedAt").s()));
  }

  static Map<String, AttributeValue> delivery(WebhookDelivery value) {
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(PARTITION, text(IntegrationTable.deliveryPartition(
        value.workspace(), value.webhook())));
    item.put(SORT, text(IntegrationTable.deliverySort(value.id())));
    item.put(TYPE, text(DELIVERY_TYPE));
    item.put("id", text(value.id().value()));
    item.put(WORKSPACE_ID, text(value.workspace().value()));
    item.put("webhookId", text(value.webhook().value()));
    item.put("eventId", text(value.eventId()));
    item.put("eventType", text(value.eventType().value()));
    item.put("occurredAt", text(instant(value.occurredAt())));
    item.put("data", text(value.data()));
    item.put("state", text(value.state().value()));
    item.put("attempts", number(value.attempts()));
    item.put(CREATED_AT, text(instant(value.createdAt())));
    item.put(TTL, number(value.createdAt()
        .plus(IntegrationTable.DELIVERY_RETENTION).getEpochSecond()));
    putOptional(item, LAST_STATUS_CODE, value.lastStatusCode() == null
        ? null
        : number(value.lastStatusCode()));
    putOptional(item, "lastResponseSummary",
        value.lastResponseSummary() == null
            ? null
            : text(value.lastResponseSummary()));
    putOptional(item, "signature", value.signature() == null
        ? null
        : text(value.signature()));
    if (value.nextAttemptAt() != null) {
      item.put(NEXT_ATTEMPT_AT, text(instant(value.nextAttemptAt())));
      item.put(SCHEDULE_PARTITION, text(SCHEDULE_VALUE));
      item.put(SCHEDULE_SORT, text(instant(value.nextAttemptAt())));
    }
    return item;
  }

  static WebhookDelivery toDelivery(Map<String, AttributeValue> item) {
    Instant nextAttemptAt = item.containsKey(NEXT_ATTEMPT_AT)
        ? Instant.parse(item.get(NEXT_ATTEMPT_AT).s())
        : null;
    return new WebhookDelivery(new DeliveryId(item.get("id").s()),
        new WorkspaceId(item.get(WORKSPACE_ID).s()),
        new WebhookId(item.get("webhookId").s()),
        item.get("eventId").s(),
        WebhookEvent.of(item.get("eventType").s()).orElseThrow(),
        Instant.parse(item.get("occurredAt").s()),
        item.get("data").s(),
        DeliveryState.of(item.get("state").s()),
        Integer.parseInt(item.get("attempts").n()),
        item.containsKey(LAST_STATUS_CODE)
            ? Integer.valueOf(item.get(LAST_STATUS_CODE).n())
            : null,
        optionalText(item, "lastResponseSummary"),
        optionalText(item, "signature"),
        nextAttemptAt,
        Instant.parse(item.get(CREATED_AT).s()));
  }

  static Map<String, AttributeValue> receipt(IdempotencyReceipt value) {
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(PARTITION, text(IntegrationTable.workspacePartition(
        value.workspace())));
    item.put(SORT, text(IntegrationTable.receiptSort(value.actor(),
        value.key())));
    item.put(TYPE, text(RECEIPT_TYPE));
    item.put(WORKSPACE_ID, text(value.workspace().value()));
    item.put("actorId", text(value.actor().value()));
    item.put("key", text(value.key().value()));
    item.put("fingerprint", text(value.fingerprint()));
    item.put("resultId", text(value.resultId()));
    item.put(TTL, number(value.expiresAt().getEpochSecond()));
    return item;
  }

  static IdempotencyReceipt toReceipt(Map<String, AttributeValue> item) {
    return new IdempotencyReceipt(new WorkspaceId(item.get(WORKSPACE_ID).s()),
        new PersonId(item.get("actorId").s()),
        new IdempotencyKey(item.get("key").s()),
        item.get("fingerprint").s(), item.get("resultId").s(),
        Instant.ofEpochSecond(Long.parseLong(item.get(TTL).n())));
  }

  private static void putOptional(Map<String, AttributeValue> item,
      String name, AttributeValue value) {
    if (value != null) {
      item.put(name, value);
    }
  }

  private static String optionalText(Map<String, AttributeValue> item,
      String name) {
    return item.containsKey(name) ? item.get(name).s() : null;
  }
}
