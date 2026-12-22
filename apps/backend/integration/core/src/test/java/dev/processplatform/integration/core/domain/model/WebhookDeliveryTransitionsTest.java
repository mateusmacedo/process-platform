package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class WebhookDeliveryTransitionsTest {

  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  private static final Instant LEASE = NOW.plus(Duration.ofMinutes(5));

  private static WebhookDelivery pending() {
    return WebhookDelivery.pending(new DeliveryId("1765972800000-dlv1"),
        new WorkspaceId("w-1"), new WebhookId("sub-1"), "evt-1",
        WebhookEvent.RUN_CLOSED, NOW, "{}", NOW);
  }

  @Test
  void claimingCountsTheAttemptAndLeasesTheDelivery() {
    WebhookDelivery claimed = pending().claimed(LEASE);

    assertEquals(DeliveryState.IN_PROGRESS, claimed.state());
    assertEquals(1, claimed.attempts());
    assertEquals(LEASE, claimed.nextAttemptAt());
  }

  @Test
  void reservingKeepsTheStateAndTheCountAndMovesOnlyTheInstant() {
    WebhookDelivery reserved = pending().reserved(LEASE);

    assertEquals(DeliveryState.PENDING, reserved.state());
    assertEquals(0, reserved.attempts());
    assertEquals(LEASE, reserved.nextAttemptAt());
  }

  @Test
  void aDeliveredAttemptClearsTheScheduleAndKeepsTheResponse() {
    WebhookDelivery delivered = pending().claimed(LEASE).delivered(204, "ok");

    assertEquals(DeliveryState.DELIVERED, delivered.state());
    assertEquals(204, delivered.lastStatusCode());
    assertEquals("ok", delivered.lastResponseSummary());
    assertNull(delivered.nextAttemptAt());
  }

  @Test
  void aRetryReturnsToPendingAtTheGivenInstant() {
    Instant next = NOW.plus(Duration.ofMinutes(1));

    WebhookDelivery retry = pending().claimed(LEASE)
        .retryAt(next, 503, "indisponível");

    assertEquals(DeliveryState.PENDING, retry.state());
    assertEquals(next, retry.nextAttemptAt());
    assertEquals(503, retry.lastStatusCode());
  }

  @Test
  void aFailedDeliveryClearsTheSchedule() {
    WebhookDelivery failed = pending().claimed(LEASE).failed(null,
        "destino_recusado");

    assertEquals(DeliveryState.FAILED, failed.state());
    assertNull(failed.lastStatusCode());
    assertNull(failed.nextAttemptAt());
  }

  @Test
  void theResponseSummaryIsCutAtItsLimit() {
    String long300 = "x".repeat(300);

    assertEquals(WebhookDelivery.RESPONSE_SUMMARY_MAX,
        WebhookDelivery.summarize(long300).length());
  }
}
