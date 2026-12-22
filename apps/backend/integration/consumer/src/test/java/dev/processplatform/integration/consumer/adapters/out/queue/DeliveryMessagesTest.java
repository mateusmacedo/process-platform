package dev.processplatform.integration.consumer.adapters.out.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;

class DeliveryMessagesTest {

  private static final DeliveryAttempt ATTEMPT = new DeliveryAttempt(
      new WorkspaceId("w-1"), new WebhookId("sub-1"),
      new DeliveryId("1765972800000-dlv1"), 3,
      Instant.parse("2026-12-17T12:05:00.123Z"));

  @Test
  void decodesWhatItEncoded() throws JsonProcessingException {
    assertEquals(ATTEMPT,
        DeliveryMessages.decode(DeliveryMessages.encode(ATTEMPT)));
  }

  @Test
  void writesTheDueInstantAsItWasStored() {
    assertEquals("{\"workspaceId\":\"w-1\",\"webhookId\":\"sub-1\","
        + "\"deliveryId\":\"1765972800000-dlv1\",\"attempts\":3,"
        + "\"dueAt\":\"2026-12-17T12:05:00.123Z\"}",
        DeliveryMessages.encode(ATTEMPT));
  }

  @Test
  void rejectsAMessageWithoutTheAttemptCount() {
    assertThrows(IllegalArgumentException.class, () -> DeliveryMessages.decode(
        "{\"workspaceId\":\"w-1\",\"webhookId\":\"sub-1\","
            + "\"deliveryId\":\"d\",\"dueAt\":\"2026-12-17T12:05:00Z\"}"));
  }

  @Test
  void rejectsAMessageWithANegativeAttemptCount() {
    assertThrows(IllegalArgumentException.class, () -> DeliveryMessages.decode(
        "{\"workspaceId\":\"w-1\",\"webhookId\":\"sub-1\","
            + "\"deliveryId\":\"d\",\"attempts\":-1,"
            + "\"dueAt\":\"2026-12-17T12:05:00Z\"}"));
  }

  @Test
  void rejectsAMessageThatIsNotJson() {
    assertThrows(JsonProcessingException.class,
        () -> DeliveryMessages.decode("não é json"));
  }
}
