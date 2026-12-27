package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.StartGraphs.fanning;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** A simulação de quem recebe, lança e termina por evento. */
class SimulationEventsTest {

  private static SimulationResult run(Graph drawing, RunEvent... answers) {
    return new Simulation(new ScriptedExpressions()).run(drawing, Map.of(),
        List.of(answers), PublishedGraphs.none(), Semantics.CURRENT);
  }

  private static List<String> openSteps(SimulationResult result) {
    return result.open().stream().map(RunOpenStep::step).toList();
  }

  private static <T extends RunEffect> T effect(SimulationResult result,
      Class<T> type) {
    return result.trail().stream().filter(type::isInstance).map(type::cast)
        .findFirst().orElseThrow();
  }

  @Test
  void theBoundaryCatchesTheEscalationAndTheSubprocessGoesOn() {
    Graph drawing = EscalationGraphs.guarded(
        EscalationGraphs.escalatingSubprocess("limite"),
        nonInterrupting(EscalationGraphs.catching("aviso", "sp", "limite")));

    SimulationResult result = run(drawing, complete("sp/t1"));

    assertEquals("aviso",
        effect(result, RunEffect.EscalationCaught.class).exception());
    assertTrue(openSteps(result).containsAll(List.of("sp/t3", "r-aviso")));
    assertEquals(List.of(), result.issues());
  }

  @Test
  void theMessageFiresTheBoundaryThatWaitsForIt() {
    Graph drawing = MessageGraphs.guarded(task("t"),
        MessageGraphs.catching("desistiu", "t", "cancelado"));

    SimulationResult result = run(drawing, new RunEvent.MessageReceived("t",
        null, MessageGraphs.CANCELLED, Map.of()));

    assertEquals("desistiu",
        effect(result, RunEffect.MessageCaught.class).exception());
    assertEquals(List.of("r-desistiu"), openSteps(result));
  }

  @Test
  void theSignalFiresTheBoundaryThatWaitsForIt() {
    Graph drawing = SignalGraphs.guarded(task("t"),
        SignalGraphs.catching("fechou", "t", "fechado"));

    SimulationResult result = run(drawing,
        new RunEvent.SignalReceived("t", null, SignalGraphs.CLOSED, Map.of()));

    assertEquals("fechou",
        effect(result, RunEffect.SignalCaught.class).exception());
    assertEquals(List.of("r-fechou"), openSteps(result));
  }

  @Test
  void theSignalReleasesTheStepThatWaitsForIt() {
    Graph drawing = SignalGraphs
        .awaiting(SignalGraphs.waiting("w", "fechado"));

    SimulationResult waiting = run(drawing);
    SimulationResult released = run(drawing,
        new RunEvent.SignalReceived("w", null, SignalGraphs.CLOSED, Map.of()));

    assertEquals(List.of("w"), openSteps(waiting));
    assertEquals(List.of("next"), openSteps(released));
  }

  @Test
  void theEndSendsItsMessage() {
    SimulationResult result = run(MessageGraphs.sequence(
        MessageGraphs.throwing("x", NodeKind.END, "cancelado")));

    assertTrue(result.finished());
    assertEquals(MessageGraphs.CANCELLED,
        effect(result, RunEffect.MessageSent.class).messageName());
  }

  @Test
  void theEndThrowsItsSignal() {
    SimulationResult result = run(SignalGraphs.parallel(
        List.of(SignalGraphs.throwing("x", NodeKind.END, "fechado")),
        List.of(task("other"))));

    assertEquals(SignalGraphs.CLOSED,
        effect(result, RunEffect.SignalThrown.class).signalName());
    assertEquals(List.of("other"), openSteps(result));
  }

  @Test
  void theEndThrowsTheErrorThatTheBoundaryCatches() {
    Graph drawing = ErrorGraphs.guarded(ErrorGraphs.failingSubprocess(),
        ErrorGraphs.catching("falta", "sp", "estoque"));

    SimulationResult result = run(drawing, complete("sp/t1"));

    assertEquals("falta",
        effect(result, RunEffect.ErrorCaught.class).exception());
    assertEquals(List.of("r-falta"), openSteps(result));
  }

  @Test
  void theEndRaisesTheEscalationAndTheOtherPathGoesOn() {
    Graph drawing = EscalationGraphs.guarded(
        EscalationGraphs.escalatingEndSubprocess("atraso"),
        nonInterrupting(EscalationGraphs.catching("aviso", "sp", "atraso")));

    SimulationResult result = run(drawing, complete("sp/t1"));

    assertEquals("aviso",
        effect(result, RunEffect.EscalationCaught.class).exception());
    assertTrue(openSteps(result).containsAll(List.of("sp/t2", "r-aviso")));
  }

  @Test
  void everyExitOfTheStartOpensAndTheLastEndFinishesTheProcess() {
    Graph drawing = fanning(plain("s"), "a", "b");

    SimulationResult started = run(drawing);
    SimulationResult half = run(drawing, complete("a"));
    SimulationResult whole = run(drawing, complete("a"), complete("b"));

    assertEquals(List.of("a", "b"), openSteps(started));
    assertFalse(half.finished());
    assertEquals(List.of("b"), openSteps(half));
    assertTrue(whole.finished());
  }
}
