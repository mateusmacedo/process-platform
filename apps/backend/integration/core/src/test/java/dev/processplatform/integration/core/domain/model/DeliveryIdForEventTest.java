package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class DeliveryIdForEventTest {

  private static final Instant OCCURRED = Instant.parse("2026-12-17T11:59:00Z");
  private static final WebhookId WEBHOOK = new WebhookId("sub-1");

  @Test
  void theSameWebhookAndEventAlwaysGetTheSameId() {
    assertEquals(DeliveryId.forEvent(OCCURRED, WEBHOOK, "evt-1"),
        DeliveryId.forEvent(OCCURRED, WEBHOOK, "evt-1"));
  }

  @Test
  void theIdChangesWithTheWebhookOrTheEvent() {
    DeliveryId original = DeliveryId.forEvent(OCCURRED, WEBHOOK, "evt-1");

    assertNotEquals(original, DeliveryId.forEvent(OCCURRED,
        new WebhookId("sub-2"), "evt-1"));
    assertNotEquals(original, DeliveryId.forEvent(OCCURRED, WEBHOOK, "evt-2"));
  }

  @Test
  void thePrefixIsTheOccurrenceInMillisecondsWithThirteenDigits() {
    String id = DeliveryId.forEvent(OCCURRED, WEBHOOK, "evt-1").value();

    assertEquals(String.format("%013d", OCCURRED.toEpochMilli()),
        id.substring(0, 13));
    assertEquals('-', id.charAt(13));
  }

  @Test
  void issuedIdsStartWithTheCreationInstant() {
    String id = DeliveryId.issue(OCCURRED).value();

    assertEquals(String.format("%013d", OCCURRED.toEpochMilli()),
        id.substring(0, 13));
  }
}
