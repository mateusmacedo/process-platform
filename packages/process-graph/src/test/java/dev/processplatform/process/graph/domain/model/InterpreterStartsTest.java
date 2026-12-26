package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.refusedStart;
import static dev.processplatform.process.graph.domain.model.RunDriver.startedAt;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.at;
import static dev.processplatform.process.graph.domain.model.StartGraphs.by;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.fanning;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterStartsTest {

  private static final Map<String, Object> ORDER_DATA = Map.of("numero", 42.0,
      "cliente", "Ana");

  private static RunEffect.ProcessStarted startOf(RunDriver run) {
    return run.effect(RunEffect.ProcessStarted.class);
  }

  @Test
  void theOnlyPlainStartIsTakenWhenNobodyChooses() {
    RunDriver run = RunDriver
        .started(alternatives(byMessage("sm", "pedido"), plain("s")));

    assertEquals(List.of("t-s"), run.refs());
    assertEquals(new RunEffect.ProcessStarted(), startOf(run));
  }

  @Test
  void onlyTheChosenPlainStartRuns() {
    RunDriver run = startedAt(alternatives(plain("a"), plain("b")), at("b"));

    assertEquals(List.of("t-b"), run.refs());
    assertEquals(new RunEffect.ProcessStarted("b", "b", null, null),
        startOf(run));
  }

  @Test
  void theStartedEffectComesFirst() {
    RunDriver run = startedAt(alternatives(byMessage("sm", "pedido")),
        by("sm", ORDER_DATA));

    assertEquals(startOf(run), run.effects().getFirst());
  }

  @Test
  void refusesToGuessBetweenPlainStarts() {
    assertEquals(RunRefusal.START_NOT_CHOSEN, refusedStart(
        alternatives(plain("a"), plain("b")), StartPoint.unchosen()));
  }

  @Test
  void refusesAPlainStartWhenEveryStartWaitsForAnEvent() {
    assertEquals(RunRefusal.ONLY_EVENT_STARTS, refusedStart(
        alternatives(byMessage("sm", "pedido")), StartPoint.unchosen()));
  }

  @Test
  void refusesAStartThatDoesNotExist() {
    Graph process = alternatives(plain("s"));

    assertEquals(RunRefusal.UNKNOWN_START, refusedStart(process, at("x")));
    assertEquals(RunRefusal.UNKNOWN_START, refusedStart(process, at("t-s")));
  }

  @Test
  void refusesAnEventStartWithoutItsEvent() {
    assertEquals(RunRefusal.START_BY_EVENT, refusedStart(
        alternatives(plain("s"), byMessage("sm", "pedido")), at("sm")));
  }

  @Test
  void refusesAnEventTheStartDoesNotWaitFor() {
    Graph process = alternatives(plain("s"), byMessage("sm", "pedido"),
        bySignal("ss", "parada"), byCycle("st", "R/PT1H"));

    assertEquals(RunRefusal.UNKNOWN_START_EVENT,
        refusedStart(process, by("s", Map.of())));
    for (String start : List.of("sm", "ss", "st")) {
      assertEquals(RunRefusal.UNKNOWN_START_EVENT, refusedStart(process,
          new StartPoint.Triggered(start, "outra", Map.of())));
    }
  }

  @Test
  void refusesAProcessWithoutAStart() {
    assertEquals(RunRefusal.MISSING_START, refusedStart(
        graph(List.of(task("t")), List.of()), StartPoint.unchosen()));
  }

  @Test
  void eachLinkOfTheStartGetsAToken() {
    RunDriver run = RunDriver.started(fanning(plain("s"), "a", "b", "c"));

    assertEquals(List.of("a", "b", "c"), run.refs());

    run.apply(complete("b"));

    assertEquals(List.of("a", "c"), run.refs());
    assertEquals(RunState.Status.RUNNING, run.state().status());
  }

  @Test
  void theLinksOfTheStartMeetInAJoin() {
    RunDriver run = RunDriver.started(graph(
        List.of(plain("s"), task("a"), task("b"),
            node("j", NodeKind.PARALLEL_JOIN), task("after"), end("e")),
        List.of(link("s", "a"), link("s", "b"), link("a", "j"), link("b", "j"),
            link("j", "after"), link("after", "e"))));

    run.apply(complete("a"));

    assertEquals(List.of("b", "j"), run.refs());

    run.apply(complete("b"));

    assertEquals(List.of("after"), run.refs());
  }

  @Test
  void aStartWithoutALinkEndsTheRun() {
    RunDriver run = RunDriver.started(graph(List.of(plain("s")), List.of()));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  @Test
  void theMessageThatStartsTheRunIsKeptInTheStart() {
    RunDriver run = startedAt(
        alternatives(capturing(byMessage("sm", "pedido"), "pedido")),
        by("sm", ORDER_DATA));

    assertEquals(List.of("t-sm"), run.refs());
    assertEquals(Map.of("pedido.numero", 42.0, "pedido.cliente", "Ana"),
        run.values("sm"));
    assertEquals(new RunEffect.ProcessStarted("sm", "sm",
        EventDefinition.Type.MESSAGE, ORDER), startOf(run));
  }

  @Test
  void theMessageThatStartsTheRunGivesTheFirstKeyValues() {
    RunDriver run = startedAt(
        alternatives(byMessage("sm", "pedido"))
            .withDeclarations(CorrelationGraphs.orderOnly()),
        by("sm", Map.of("numero", 42)));

    RunEffect.CorrelationUpdated learned = run
        .effect(RunEffect.CorrelationUpdated.class);

    assertEquals(CorrelationGraphs.ORDER_KEY, learned.keyName());
    assertEquals(RunEffect.KeyOrigin.RECEIVED, learned.origin());
    assertFalse(run.state().keys().isEmpty());
  }

  @Test
  void tellsWhichFieldsOfTheStartingMessageDoNotFit() {
    RunDriver run = startedAt(
        alternatives(capturing(byMessage("sm", "pedido"), "pedido")),
        by("sm", Map.of("numero", "quarenta", "cliente", "Ana")));

    assertEquals(List.of("numero"),
        run.effect(RunEffect.MessageMismatched.class).fields());
    assertEquals(Map.of("pedido.cliente", "Ana"), run.values("sm"));
  }

  @Test
  void theSignalThatStartsTheRunIsKeptInTheStart() {
    RunDriver run = startedAt(
        alternatives(capturing(bySignal("ss", "parada"), "aviso")),
        by("ss", Map.of("motivo", "prazo")));

    assertEquals(Map.of("aviso.motivo", "prazo"), run.values("ss"));
    assertEquals(new RunEffect.ProcessStarted("ss", "ss",
        EventDefinition.Type.SIGNAL, STOP), startOf(run));
    assertTrue(RunSubscriptions.of(run.plan(), run.state()).isEmpty());
  }

  @Test
  void tellsWhichFieldsOfTheStartingSignalDoNotFit() {
    RunDriver run = startedAt(
        alternatives(capturing(bySignal("ss", "parada"), "aviso")),
        by("ss", Map.of("motivo", 3)));

    assertEquals(RunPayloads.PAYLOAD_NOT_CAPTURED,
        run.effect(RunEffect.NodeProblem.class).code());
  }

  @Test
  void theTimeThatStartsTheRunLeavesNoClockBehind() {
    RunDriver run = startedAt(alternatives(byCycle("st", "R/PT1H")),
        by("st", Map.of()));

    assertEquals(List.of("t-st"), run.refs());
    assertEquals(EventDefinition.Type.TIMER, startOf(run).trigger());
    assertNull(startOf(run).eventName());
    assertTrue(run.state().stepTimers().isEmpty());
  }

  @Test
  void aStartingEventWithoutValuesHasNone() {
    assertEquals(Map.of(),
        new StartPoint.Triggered("st", "def-st", null).values());
  }

  @Test
  void theValuesOfTheStartingEventDoNotChangeLater() {
    Map<String, Object> values = new HashMap<>(Map.of("motivo", "prazo"));
    StartPoint.Triggered point = new StartPoint.Triggered("ss", "def-ss",
        values);

    values.clear();

    assertEquals(Map.of("motivo", "prazo"), point.values());
  }

  @Test
  void aSubprocessWithOnlyEventStartsIsNotOpened() {
    Node inner = RunGraphs.subprocess("sp",
        graph(List.of(byMessage("is", "pedido"), task("it"), end("ie")),
            List.of(link("is", "it"), link("it", "ie"))));

    RunLevel plan = RunGraphs.plan(MessageGraphs.sequence(inner));

    assertNull(plan.step("sp").orElseThrow().inner());
  }

  @Test
  void aSubprocessTakesItsPlainStart() {
    Node inner = RunGraphs.subprocess("sp",
        graph(List.of(byMessage("im", "pedido"), plain("is"), task("it"),
            end("ie")), List.of(link("is", "it"), link("it", "ie"))));

    RunDriver run = RunDriver.started(MessageGraphs.sequence(inner));

    assertEquals(List.of("sp", "sp/it"), run.refs());
  }

  @Test
  void aRunIsNotResumedInALinkOfTheStart() {
    RunLevel plan = RunGraphs.plan(fanning(plain("s"), "a", "b"));
    ResumeEntry entry = new ResumeEntry("a", "token-1", 2, List.of(), Map.of(),
        Map.of(), null, null, null);

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .resume(plan, entry);

    assertEquals(new InterpreterResult.Refused(RunRefusal.RESUME_IN_PARALLEL),
        result);
  }

  @Test
  void aLoopAfterTheSecondStartKnowsItsInnerLoops() {
    RunLevel plan = RunGraphs.plan(graph(
        List.of(plain("a"), task("ta"), plain("b"), RunGraphs.loop("out", 3),
            RunGraphs.loop("in", 2), task("t"), end("e")),
        List.of(link("a", "ta"), link("ta", "e"), link("b", "out"),
            link("out", Ports.NEXT, "in"), link("in", Ports.NEXT, "t"),
            link("t", "in"), link("in", Ports.EXHAUSTED, "out"),
            link("out", Ports.EXHAUSTED, "e"))));

    assertEquals(List.of("in"), plan.step("out").orElseThrow().innerLoops());
  }
}
