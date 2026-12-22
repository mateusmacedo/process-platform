package dev.processplatform.integration.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.integration.core.application.service.FanOutEvent;

class BusEventTest {

  private static final String VALID = "{\"detail-type\":\"card.created.v1\","
      + "\"detail\":{\"eventId\":\"evt-1\",\"workspaceId\":\"w-1\","
      + "\"occurredAt\":\"2026-12-17T11:59:00Z\","
      + "\"body\":{\"boardId\":\"b-1\"}}}";

  @Test
  void readsTheTypeTheEnvelopeAndTheBodyAsText()
      throws JsonProcessingException {
    FanOutEvent.InboundEvent event = BusEvent.of(json(VALID)).orElseThrow();

    assertEquals("evt-1", event.eventId());
    assertEquals("card.created.v1", event.type());
    assertEquals("w-1", event.workspace().value());
    assertEquals("{\"boardId\":\"b-1\"}", event.data());
  }

  @Test
  void refusesAnEventMissingAnyFieldTheFanOutNeeds()
      throws JsonProcessingException {
    assertTrue(
        BusEvent.of(json(VALID.replace("card.created.v1", ""))).isEmpty());
    assertTrue(BusEvent.of(json(VALID.replace("evt-1", ""))).isEmpty());
    assertTrue(BusEvent.of(json(VALID.replace("\"w-1\"", "\"\""))).isEmpty());
    assertTrue(
        BusEvent.of(json(VALID.replace("{\"boardId\":\"b-1\"}", "\"x\"")))
            .isEmpty());
    assertTrue(BusEvent.of(json(VALID.replace("2026-12-17T11:59:00Z", "ontem")))
        .isEmpty());
  }

  @Test
  void emptyIsTheAnswerForAnythingThatIsNotAnEvent()
      throws JsonProcessingException {
    assertEquals(Optional.empty(), BusEvent.of(json("{}")));
  }

  private static com.fasterxml.jackson.databind.JsonNode json(String text)
      throws JsonProcessingException {
    return new ObjectMapper().readTree(text);
  }
}
