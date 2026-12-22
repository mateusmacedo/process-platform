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
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.CREATE_CARD,
            Map.of("title", "Novo", "boardId", "outro")));

    assertEquals(IntegrationError.Code.INBOUND_MESSAGE_INVALID, error.code());
    assertEquals("boardId", error.fields().get(0).name());
  }

  @Test
  void cardRefusesATitleLongerThanTheBoardLimit() {
    String title = "x".repeat(InboundPayload.TITLE_MAX_LENGTH + 1);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.CREATE_CARD,
            Map.of("title", title)));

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
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.SIGNAL_RUN,
            Map.of("runId", "run-1")));

    assertEquals("eventName", error.fields().get(0).name());
  }

  @Test
  void signalRefusesTheDataField() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> InboundPayload.parse(InboundKind.SIGNAL_RUN, Map.of("runId",
            "run-1", "eventName", "pago", "data", "{}")));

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
