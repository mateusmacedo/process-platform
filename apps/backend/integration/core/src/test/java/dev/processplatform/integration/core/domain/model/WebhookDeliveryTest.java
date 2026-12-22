package dev.processplatform.integration.core.domain.model;

import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

class WebhookDeliveryTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");

  private static WebhookDelivery withState(DeliveryState state) {
    return new WebhookDelivery(new DeliveryId("1-dlv"), WORKSPACE, WEBHOOK,
        "evt-1", WebhookEvent.TASK_DECIDED, NOW, "{}", state, 3, 503,
        "indisponível", "v1,abc", null, NOW);
  }

  @Test
  void pendingStartsWithNoAttemptsAndDueNow() {
    WebhookDelivery pending = WebhookDelivery.pending(new DeliveryId("1-dlv"),
        WORKSPACE, WEBHOOK, "evt-1", WebhookEvent.RUN_CLOSED, NOW, "{}", NOW);

    assertEquals(DeliveryState.PENDING, pending.state());
    assertEquals(0, pending.attempts());
    assertEquals(NOW, pending.nextAttemptAt());
    assertNull(pending.lastStatusCode());
  }

  @Test
  void redeliverSchedulesAClosedDeliveryForTheGivenInstant() {
    Instant later = NOW.plusSeconds(5);

    WebhookDelivery redelivery = withState(DeliveryState.FAILED)
        .redeliver(later);

    assertEquals(DeliveryState.PENDING, redelivery.state());
    assertEquals(later, redelivery.nextAttemptAt());
    assertEquals(3, redelivery.attempts());
    assertEquals(503, redelivery.lastStatusCode());
    assertEquals(new DeliveryId("1-dlv"), redelivery.id());
  }

  @Test
  void redeliverRefusesAnOpenDelivery() {
    for (DeliveryState open : new DeliveryState[]{DeliveryState.PENDING,
        DeliveryState.IN_PROGRESS}) {
      WebhookDelivery delivery = withState(open);

      IntegrationError error = assertThrows(IntegrationError.class,
          () -> delivery.redeliver(NOW));

      assertEquals(IntegrationError.Code.DELIVERY_IN_PROGRESS, error.code());
    }
  }

  @Test
  void summarizeKeepsShortResponsesAndCutsLongOnes() {
    assertEquals("ok", WebhookDelivery.summarize("  ok  "));
    assertNull(WebhookDelivery.summarize(null));
    String cut = WebhookDelivery.summarize("x".repeat(400));
    assertEquals(WebhookDelivery.RESPONSE_SUMMARY_MAX, cut.length());
  }

  @Test
  void summarizeReplacesControlCharacters() {
    assertEquals("linha um linha dois",
        WebhookDelivery.summarize("linha um\nlinha\tdois"));
  }

  @Test
  void deliveryIdHasTheTimePrefixAndAUuidSuffix() {
    DeliveryId id = DeliveryId.issue(NOW);

    assertTrue(id.value().startsWith(String.valueOf(NOW.toEpochMilli())));
    assertEquals(13 + 1 + 32, id.value().length());
  }

  @Test
  void laterDeliveriesSortAfterEarlierOnes() {
    DeliveryId earlier = DeliveryId.issue(NOW);
    DeliveryId later = DeliveryId.issue(NOW.plusMillis(1));

    assertTrue(earlier.value().compareTo(later.value()) < 0);
  }
}
