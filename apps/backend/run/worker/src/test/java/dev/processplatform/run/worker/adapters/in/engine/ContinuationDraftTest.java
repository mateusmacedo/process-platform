package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.run.core.domain.model.MessageVerdict;

/** O que a execução deixa de levar para o histórico seguinte. */
class ContinuationDraftTest {

  private static final Logger LOG = LoggerFactory
      .getLogger(ContinuationDraftTest.class);
  private static final RunDriver RUN = RunDriver
      .started(guarded(node("a", NodeKind.HUMAN_TASK)));
  private static final MessageVerdict.Accepted ACCEPTED = new MessageVerdict.Accepted(
      List.of());

  private static List<String> ids(int count) {
    return IntStream.range(0, count).mapToObj(number -> "e-" + number)
        .toList();
  }

  private static RunContinuation numbered(ContinuationDraft draft,
      Map<String, MessageVerdict.Accepted> messages) {
    MessageExchange exchange = new MessageExchange(LOG,
        new WorkflowMeasures());
    exchange.restore(messages, RUN.plan(), RUN.state());
    return draft.numbered(2, RUN.state(), exchange, new BoundaryClocks(LOG),
        new ChildEscalations());
  }

  @Test
  void theDraftCarriesThatOlderDeliveriesWereArchived() {
    assertTrue(numbered(new ContinuationDraft().archived(true), Map.of())
        .applied().archived());
  }

  @Test
  void onlyTheLatestDeliveriesAreCarriedInTheOrderTheyArrived() {
    List<String> arrived = ids(ContinuationDraft.KEPT + 5);
    Map<String, MessageVerdict.Accepted> messages = new LinkedHashMap<>();
    arrived.forEach(id -> messages.put(id, ACCEPTED));

    RunContinuation.Applied applied = numbered(new ContinuationDraft()
        .applied(arrived, arrived, arrived).received(arrived), messages)
        .applied();

    List<String> latest = arrived.subList(5, arrived.size());
    assertEquals(latest, applied.answers());
    assertEquals(latest, applied.expiries());
    assertEquals(latest, applied.broadcasts());
    assertEquals(latest, applied.requests());
    assertEquals(latest, List.copyOf(applied.messages().keySet()));
  }

  @Test
  void fewDeliveriesAreAllCarried() {
    List<String> arrived = ids(3);

    RunContinuation.Applied applied = numbered(
        new ContinuationDraft().applied(arrived, arrived, arrived),
        arrived.stream().collect(Collectors.toMap(id -> id, id -> ACCEPTED)))
        .applied();

    assertEquals(arrived, applied.answers());
    assertEquals(List.of(), applied.requests());
    assertEquals(3, applied.messages().size());
  }

  @Test
  void theWaitsKeepTheInstantsOfTheirClocks() {
    Instant due = Instant.parse("2026-12-24T12:00:00Z");
    Instant armed = Instant.parse("2026-12-24T11:00:00Z");
    ContinuationDraft draft = new ContinuationDraft();
    draft.waits("token-1", "TASK", due, null);
    draft.waits("token-2", "SIGNAL", null, null);
    draft.waits("token-3", "TIMER", due, armed);
    draft.undoes("pagar");

    RunContinuation carried = numbered(draft, Map.of());

    assertEquals(2, carried.number());
    assertEquals(RUN.state(), carried.state());
    assertEquals(List.of(new RunContinuation.Waiting("token-1", "TASK", due),
        new RunContinuation.Waiting("token-2", "SIGNAL", null),
        new RunContinuation.Waiting("token-3", "TIMER", due, armed)),
        carried.waiting());
    assertEquals(List.of("pagar"), carried.compensable());
    assertEquals(List.of(), carried.clocks());
  }
}
