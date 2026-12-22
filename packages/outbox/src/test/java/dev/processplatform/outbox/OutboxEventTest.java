package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;

class OutboxEventTest {

  @Test
  void publishesTheEnvelopeWithTheBodyAsAnObject() {
    ObjectNode message = Samples.start().message().orElseThrow();

    assertEquals("e-1", message.path("eventId").asText());
    assertEquals("run.start-requested.v1", message.path("type").asText());
    assertEquals("w-1", message.path("workspaceId").asText());
    assertEquals("c-1", message.path("aggregateId").asText());
    assertEquals(8, message.path("aggregateVersion").asLong());
    assertTrue(message.path("aggregateVersion").isIntegralNumber());
    assertEquals("p-ana", message.path("actor").asText());
    assertEquals("corr-1", message.path("correlationId").asText());
    assertEquals("k-1", message.path("causationId").asText());
    assertEquals("board", message.path("origin").asText());
    assertEquals("2026-12-10T11:59:00.25Z",
        message.path("occurredAt").asText());
    assertEquals("r-1", message.path("body").path("runId").asText());
  }

  @Test
  void hasNoMessageWhenTheBodyIsNotJson() {
    assertTrue(Samples.start("{runId").message().isEmpty());
  }

  @Test
  void hasNoMessageWhenTheBodyIsNotAnObject() {
    assertTrue(Samples.start("[1, 2]").message().isEmpty());
  }
}
