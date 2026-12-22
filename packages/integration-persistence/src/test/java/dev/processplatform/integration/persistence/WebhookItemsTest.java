package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookDefinition;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WebhookUrl;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class WebhookItemsTest {

  @Test
  void subscriptionSurvivesTheRoundTrip() {
    WebhookSubscription subscription = Scenario.subscription(
        new WebhookId("sub-1"), 3);

    Map<String, AttributeValue> item = WebhookItems.subscription(subscription);
    WebhookSubscription read = WebhookItems.toSubscription(item);

    assertEquals(subscription, read);
    assertEquals("WS#w-1", item.get("pk").s());
    assertEquals("SUB#sub-1", item.get("sk").s());
    assertEquals(WebhookItems.SUBSCRIPTION_TYPE, item.get("type").s());
  }

  @Test
  void aStoredPlainHttpUrlIsReadWithoutTheStageRule() {
    WebhookDefinition definition = new WebhookDefinition("Local",
        new WebhookUrl("http://localhost/in"),
        EnumSet.of(WebhookEvent.CARD_CREATED), true);
    WebhookSubscription local = new WebhookSubscription(new WebhookId("sub-2"),
        WORKSPACE, definition, "ref", 1, false, ACTOR, ACTOR, NOW, NOW);

    assertEquals("http://localhost/in", WebhookItems
        .toSubscription(WebhookItems.subscription(local)).definition().url()
        .value());
  }

  @Test
  void deliveryWithAScheduledAttemptIsSparseInTheSchedule() {
    WebhookDelivery pending = WebhookDelivery.pending(new DeliveryId("1-dlv"),
        WORKSPACE, new WebhookId("sub-1"), "evt-1", WebhookEvent.CARD_MOVED,
        NOW, "{\"boardId\":\"b-1\"}", NOW);

    Map<String, AttributeValue> item = WebhookItems.delivery(pending);

    assertEquals("DELIVERY", item.get("gsi1pk").s());
    assertEquals("2026-12-17T12:00:00.000Z", item.get("gsi1sk").s());
    assertEquals("WS#w-1#SUB#sub-1", item.get("pk").s());
    assertEquals("DLV#1-dlv", item.get("sk").s());
  }

  @Test
  void deliveryWithoutAScheduledAttemptHasNoScheduleKeys() {
    WebhookDelivery delivered = new WebhookDelivery(new DeliveryId("1-dlv"),
        WORKSPACE, new WebhookId("sub-1"), "evt-1", WebhookEvent.CARD_MOVED,
        NOW, "{}", DeliveryState.DELIVERED, 1, null, null, null, null, NOW);

    Map<String, AttributeValue> item = WebhookItems.delivery(delivered);

    assertFalse(item.containsKey("gsi1pk"));
    assertFalse(item.containsKey("lastStatusCode"));
    assertFalse(item.containsKey("lastResponseSummary"));
    assertFalse(item.containsKey("signature"));
    assertNull(WebhookItems.toDelivery(item).nextAttemptAt());
  }

  @Test
  void deliverySurvivesTheRoundTripWithItsOptionalFields() {
    WebhookDelivery failed = new WebhookDelivery(new DeliveryId("1-dlv"),
        WORKSPACE, new WebhookId("sub-1"), "evt-1", WebhookEvent.RUN_CLOSED,
        NOW, "{\"runId\":\"r-1\"}", DeliveryState.FAILED, 4, 500, "erro",
        "v1,sig", null, NOW);

    WebhookDelivery read = WebhookItems.toDelivery(
        WebhookItems.delivery(failed));

    assertEquals(failed, read);
    assertTrue(WebhookItems.delivery(failed).containsKey("expiresAt"));
  }

  @Test
  void receiptSurvivesTheRoundTripAndKeepsItsExpiry() {
    IdempotencyReceipt receipt = IdempotencyReceipt.of(WORKSPACE, ACTOR,
        new IdempotencyKey("key-1"), "abc", "sub-1", NOW);

    Map<String, AttributeValue> item = WebhookItems.receipt(receipt);

    assertEquals("RCPT#p-1#key-1", item.get("sk").s());
    assertEquals(receipt, WebhookItems.toReceipt(item));
  }

}
