package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class WebhookPayloadTest {

  @Test
  void rendersTheEnvelopeInAFixedOrderWithTheEventDataAsIs() {
    WebhookDelivery delivery = WebhookDelivery.pending(
        new DeliveryId("1765972800000-dlv1"), new WorkspaceId("w-1"),
        new WebhookId("sub-1"), "evt-1", WebhookEvent.CARD_CREATED,
        Instant.parse("2026-12-17T11:59:00Z"), "{\"boardId\":\"b-1\"}",
        Instant.parse("2026-12-17T12:00:00Z"));

    assertEquals("{\"id\":\"1765972800000-dlv1\","
        + "\"type\":\"integration.webhook-event.v1\",\"event\":\"card.created\","
        + "\"version\":1,\"occurredAt\":\"2026-12-17T11:59:00Z\","
        + "\"workspaceId\":\"w-1\",\"data\":{\"boardId\":\"b-1\"}}",
        WebhookPayload.render(delivery));
  }

  @Test
  void escapesQuotesBackslashesAndControlCharacters() {
    assertEquals("\"a\\\"b\\\\c\\u000ad\"", WebhookPayload.quote("a\"b\\c\nd"));
  }
}
