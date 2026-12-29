package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

class InboundPayloadTest {

  @Test
  void cardAcceptsATitleAndAnOptionalDescription() {
    InboundPayload payload = InboundPayload.parse(InboundKind.CREATE_CARD,
        Map.of("title", "Novo contato", "description", "Pelo site"));

    assertEquals("card.create-requested.v1", payload.messageType());
    assertEquals("Novo contato", payload.summary());
  }

  @Test
  void cardRefusesAnUnknownField() {
    Map<String, Object> withAnotherBoard = Map.of("title", "Novo", "boardId",
        "outro");
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.CREATE_CARD, withAnotherBoard));

    assertEquals(IntegrationError.Code.INBOUND_MESSAGE_INVALID, error.code());
    assertEquals("boardId", error.fields().get(0).name());
  }

  @Test
  void cardRefusesATitleLongerThanTheBoardLimit() {
    String title = "x".repeat(InboundPayload.TITLE_MAX_LENGTH + 1);

    Map<String, Object> payload = Map.of("title", title);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.CREATE_CARD, payload));

    assertEquals("title", error.fields().get(0).name());
  }

  @Test
  void cardRefusesANonTextField() {
    Map<String, Object> body = new HashMap<>();
    body.put("title", 42);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.CREATE_CARD, body));

    assertEquals("title", error.fields().get(0).name());
  }

  @Test
  void cardRequiresTheTitle() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.CREATE_CARD, Map.of()));

    assertEquals("title", error.fields().get(0).name());
  }

  @Test
  void signalRequiresRunIdAndEventName() {
    Map<String, Object> withoutEvent = Map.of("runId", "run-1");
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.SIGNAL_RUN, withoutEvent));

    assertEquals("eventName", error.fields().get(0).name());
  }

  @Test
  void signalRefusesTheDataField() {
    Map<String, Object> dataAsText = Map.of("runId", "run-1", "eventName",
        "pago", "data", "{}");
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.SIGNAL_RUN, dataAsText));

    assertEquals("data", error.fields().get(0).name());
  }

  @Test
  void fingerprintChangesWithTheBody() {
    InboundPayload first = InboundPayload.parse(InboundKind.CREATE_CARD,
        Map.of("title", "Novo"));
    InboundPayload same = InboundPayload.parse(InboundKind.CREATE_CARD,
        Map.of("title", "Novo"));
    InboundPayload other = InboundPayload.parse(InboundKind.CREATE_CARD,
        Map.of("title", "Outro"));

    assertEquals(first.fingerprint(), same.fingerprint());
    assertNotEquals(first.fingerprint(), other.fingerprint());
  }
}
