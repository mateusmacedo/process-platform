package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.MAPPER;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.START;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.envelope;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.event;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.PersonId;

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

  @ParameterizedTest
  @MethodSource("malformedEnvelopes")
  void refusesAMalformedEnvelope(String raw, String message) {
    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, raw));

    assertEquals(message, refused.getMessage());
  }

  static Stream<Arguments> malformedEnvelopes() {
    ObjectNode blankCorrelation = envelope(START, "evt-1", "person-1");
    blankCorrelation.put("correlationId", " ");
    ObjectNode textAsBody = envelope(START, "evt-1", "person-1");
    textAsBody.put("body", "texto");
    return Stream.of(
        Arguments.of(event("task.decided.v1", envelope(START, "evt-1", "p-1")),
            "O tipo do envelope (run.start-requested.v1) não é o do"
                + " evento (task.decided.v1)"),
        Arguments.of(event(START, blankCorrelation),
            "Falta o texto correlationId"),
        Arguments.of(event(START, textAsBody), "Falta o objeto body"));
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

    String event = event(START, detail);
    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event));

    assertEquals(CHAIN_DEPTH_REFUSED, refused.getMessage());
  }

  @Test
  void refusesAChainDepthThatIsText() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("chainDepth", "1").put("automationId", "auto-1");

    String event = event(START, detail);
    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event));

    assertEquals(CHAIN_DEPTH_REFUSED, refused.getMessage());
  }

  @Test
  void refusesABlankAutomation() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("chainDepth", 1).put("automationId", " ");

    String event = event(START, detail);
    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event));

    assertEquals("A automação da cadeia não é um texto",
        refused.getMessage());
  }

  @Test
  void refusesAnAutomationWithoutDepth() {
    ObjectNode detail = envelope(START, "evt-1", "person-1");
    detail.put("automationId", "auto-1");

    String event = event(START, detail);
    MalformedMessage refused = assertThrows(MalformedMessage.class,
        () -> InboxMessage.parse(MAPPER, event));

    assertEquals("A automação da cadeia pede profundidade maior que 0",
        refused.getMessage());
  }
}
