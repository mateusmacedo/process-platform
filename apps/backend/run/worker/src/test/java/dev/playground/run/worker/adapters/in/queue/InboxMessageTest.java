package dev.playground.run.worker.adapters.in.queue;

import static dev.playground.run.worker.adapters.in.queue.InboxSamples.MAPPER;
import static dev.playground.run.worker.adapters.in.queue.InboxSamples.START;
import static dev.playground.run.worker.adapters.in.queue.InboxSamples.envelope;
import static dev.playground.run.worker.adapters.in.queue.InboxSamples.event;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.run.core.domain.model.Actor;
import dev.playground.run.core.domain.model.CausalChain;
import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.PersonId;
import org.junit.jupiter.api.Test;

class InboxMessageTest {

  private static final String CHAIN_DEPTH_REFUSED = "A profundidade da cadeia não é um inteiro maior ou igual a zero";

  @Test
  void readsTheEnvelopeFromTheEventBridgeDetail() {
    InboxMessage message = InboxMessage.parse(MAPPER, event(START, "evt-1"));

    assertEquals("evt-1", message.eventId());
    assertEquals(START, message.type());
    assertEquals("ws-1", message.workspaceId());
    assertEquals("run-1", message.body().path("runId").asText());
  }

  @Test
  void buildsTheCommandContextKeyedByTheEventId() {
    CommandContext context = InboxMessage
        .parse(MAPPER, event(START, "evt-1")).context();

    assertEquals("evt-1", context.key().value());
    assertEquals(Actor.of(new PersonId("person-1")), context.actor());
    assertEquals("corr-1", context.correlationId());
    assertTrue(context.requestHash().matches("[0-9a-f]{64}"));
  }

  @Test
  void signsTheContextAsTheSystemWhenThePolicyActed() {
    String raw = event(START, envelope(START, "evt-1", "system"));

    assertEquals(Actor.system(), InboxMessage.parse(MAPPER, raw).context()
        .actor());
  }

  @Test
  void hashesTheSameDetailTheSameWayInEveryDelivery() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    String first = event(START, detail);
    String redelivered = first.replace("\"eb-1\"", "\"eb-2\"");

    assertEquals(InboxMessage.parse(MAPPER, first).context().requestHash(),
        InboxMessage.parse(MAPPER, redelivered).context().requestHash());
    assertNotEquals(InboxMessage.parse(MAPPER, first).context().requestHash(),
        InboxMessage.parse(MAPPER, event(START, "evt-2")).context()
            .requestHash());
  }

  @Test
  void refusesABodyThatIsNotJson() {
    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, "não é json"));

    assertEquals("O corpo não é JSON", refused.getMessage());
  }

  @Test
  void refusesAnEventWithoutTheEnvelope() {
    String raw = MAPPER.createObjectNode().put("detail-type", START)
        .toString();

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, raw));

    assertEquals("Falta o objeto detail", refused.getMessage());
  }

  @Test
  void refusesAnEnvelopeOfAnotherTypeThanTheEvent() {
    String raw = event("task.decided.v1", envelope(START, "evt-1", "p-1"));

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, raw));

    assertEquals("O tipo do envelope (run.start-requested.v1) não é o do"
        + " evento (task.decided.v1)", refused.getMessage());
  }

  @Test
  void refusesAnEnvelopeWithoutARequiredText() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("correlationId", " ");

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event(START, detail)));

    assertEquals("Falta o texto correlationId", refused.getMessage());
  }

  @Test
  void refusesAnEnvelopeWithoutTheBody() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("body", "texto");

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event(START, detail)));

    assertEquals("Falta o objeto body", refused.getMessage());
  }

  @Test
  void refusesAnEventIdThatIsNotAnIdempotencyKey() {
    String raw = event(START, "evento com espaço");

    assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, raw));
  }

  @Test
  void readsAPersonEventAsDepthZeroWithoutAutomation() {
    CommandContext context = InboxMessage
        .parse(MAPPER, event(START, "evt-1")).context();

    assertEquals(CausalChain.person(), context.chain());
  }

  @Test
  void readsTheChainOfAnAutomationEvent() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("chainDepth", 2).put("automationId", "auto-1");

    CommandContext context = InboxMessage
        .parse(MAPPER, event(START, detail)).context();

    assertEquals(CausalChain.of(2, "auto-1"), context.chain());
  }

  @Test
  void refusesANegativeChainDepth() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("chainDepth", -1).put("automationId", "auto-1");

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event(START, detail)));

    assertEquals(CHAIN_DEPTH_REFUSED, refused.getMessage());
  }

  @Test
  void refusesAChainDepthThatIsText() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("chainDepth", "1").put("automationId", "auto-1");

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event(START, detail)));

    assertEquals(CHAIN_DEPTH_REFUSED, refused.getMessage());
  }

  @Test
  void refusesABlankAutomation() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("chainDepth", 1).put("automationId", " ");

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event(START, detail)));

    assertEquals("A automação da cadeia não é um texto",
        refused.getMessage());
  }

  @Test
  void refusesAnAutomationWithoutDepth() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("automationId", "auto-1");

    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event(START, detail)));

    assertEquals("A profundidade e a automação da cadeia não batem",
        refused.getMessage());
  }
}
