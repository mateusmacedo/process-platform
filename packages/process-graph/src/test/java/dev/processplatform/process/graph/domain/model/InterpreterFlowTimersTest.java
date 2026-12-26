package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.WITHOUT_FLOW_EVENTS;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.cycling;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.dated;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.lasting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O tempo da definição de evento no temporizador e na espera por evento: arma
 * quando a ficha chega, vence uma vez e leva a ficha adiante.
 */
class InterpreterFlowTimersTest {

  private static final String DATE = "2026-12-25T10:00Z";
  private static final Instant ARRIVAL = Instant.parse("2026-12-24T09:30:00Z");

  private static RunEvent due(String step) {
    return new RunEvent.DeadlineReached(step, null, null);
  }

  private static List<RunTimer> armedTimes(RunDriver run) {
    return run.state().stepTimers().stream().map(RunStepTimer::timer).toList();
  }

  private static Instant dueOf(RunDriver run) {
    return armedTimes(run).get(0).dueAt(ARRIVAL);
  }

  private static RunOpenStep onlyOpen(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(), new ScriptedExpressions())
        .get(0);
  }

  @ParameterizedTest
  @EnumSource(names = {"TIMER", "WAIT_EVENT"})
  void theStepWaitsForItsTimeAndGoesOnWhenItIsDue(NodeKind kind) {
    RunDriver run = RunDriver
        .started(chain(lasting("w", kind, "PT2H"), task("next")));

    String token = run.state().tokens().get(0).id();
    assertEquals(RunStep.Waiting.TIME,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(
        List.of(new RunStepTimer("w", token, new RunTimer(null, "PT2H"))),
        run.state().stepTimers());

    run.apply(due("w"));

    assertEquals(List.of("next"), run.refs());
    assertEquals(RunEffect.ResolvedBy.DEADLINE,
        run.effect(RunEffect.StepResolved.class).by());
    assertEquals(List.of(), run.state().stepTimers());
  }

  @Test
  void theOpenStepSaysTheCalculatedTime() {
    RunDriver run = RunDriver
        .started(chain(lasting("w", NodeKind.TIMER, "PT2H")));

    RunOpenStep open = onlyOpen(run);

    assertEquals(new RunTimer(null, "PT2H"), open.times().timer());
    assertNull(open.times().duration());
    assertEquals(RunStep.Waiting.TIME, open.waiting());
  }

  @Test
  void theDateIsTheOneOfTheDrawing() {
    RunDriver run = RunDriver.started(chain(dated("w", NodeKind.TIMER, DATE)));

    assertEquals(List.of(new RunTimer(DATE, null)), armedTimes(run));
    assertEquals(Instant.parse("2026-12-25T10:00:00Z"), dueOf(run));
  }

  @Test
  void aDateAlreadyGoneIsDueInThePast() {
    RunDriver run = RunDriver
        .started(chain(dated("w", NodeKind.TIMER, "2020-01-01T08:00Z")));

    assertTrue(dueOf(run).isBefore(ARRIVAL));
    run.apply(due("w"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void theCycleIsDueOnceAtTheNextOccurrence() {
    RunDriver run = RunDriver.started(chain(
        cycling("w", NodeKind.TIMER, "R/2026-12-01T10:00Z/P1D"),
        task("next")));

    assertEquals(Instant.parse("2026-12-24T10:00:00Z"), dueOf(run));
    run.apply(due("w"));

    assertEquals(List.of("next"), run.refs());
    assertEquals(List.of(), run.state().stepTimers());
  }

  @Test
  void theCycleWithoutAFutureOccurrenceIsDueOnArrival() {
    RunDriver run = RunDriver.started(
        chain(cycling("w", NodeKind.TIMER, "R2/2020-01-01T10:00Z/P1D")));

    assertEquals(ARRIVAL, dueOf(run));
  }

  @Test
  void theExpressionIsCalculatedWithTheDataOnArrival() {
    Node order = withFields(task("pedido"),
        field("prazo", "text").withKey("prazo"));
    RunDriver run = RunDriver.started(chain(order,
        lasting("w", NodeKind.TIMER, "etapas.pedido.prazo")));
    assertEquals(List.of(), run.state().stepTimers());

    run.apply(complete("pedido", Map.of("prazo", " PT2H ")));

    assertEquals(List.of(new RunTimer(null, "PT2H")), armedTimes(run));
  }

  private static Stream<Node> withoutTime() {
    return Stream.of(lasting("w", NodeKind.TIMER, "falha"),
        lasting("w", NodeKind.WAIT_EVENT, "numero"),
        dated("w", NodeKind.TIMER, "texto"),
        cycling("w", NodeKind.WAIT_EVENT, "texto"),
        lasting("w", NodeKind.TIMER, null));
  }

  @ParameterizedTest
  @MethodSource("withoutTime")
  void withoutAUsableTimeTheStepIsLeftToAPerson(Node wait) {
    ExpressionEngine expressions = new ScriptedExpressions()
        .failing("falha", "O dado não existe.").returning("numero", 2.0)
        .returning("texto", "amanhã");
    RunDriver run = RunDriver.started(chain(wait, task("next")), expressions);

    assertEquals(RunClocks.NOT_EVALUATED,
        run.effect(RunEffect.NodeProblem.class).code());
    assertEquals(RunStep.Waiting.PERSON,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(RunStep.Waiting.PERSON, onlyOpen(run).waiting());
    assertEquals(List.of(), run.state().stepTimers());
    assertEquals(RunRefusal.STEP_TIMER_NOT_ARMED, run.refuse(due("w")));
  }

  @Test
  void thePersonTakesOnTheStepWhoseTimeWasNotCalculated() {
    RunDriver run = RunDriver.started(
        chain(lasting("w", NodeKind.TIMER, "falha"), task("next")),
        new ScriptedExpressions().failing("falha", "O dado não existe."));

    run.apply(complete("w"));

    assertEquals(List.of("next"), run.refs());
    assertEquals(RunEffect.ResolvedBy.PERSON,
        run.effect(RunEffect.StepResolved.class).by());
  }

  @Test
  void theProblemCarriesTheReasonAndWhoTheStepWasLeftTo() {
    RunDriver run = RunDriver.started(
        chain(lasting("w", NodeKind.TIMER, "falha")),
        new ScriptedExpressions().failing("falha", "O dado não existe."));

    assertEquals("Tempo da espera não calculado. O dado não existe. A etapa "
        + "ficou com uma pessoa.",
        run.effect(RunEffect.NodeProblem.class).message());
  }

  @Test
  void aTimedWaitTakesNeitherAMessageNorASignal() {
    RunDriver run = RunDriver
        .started(chain(lasting("w", NodeKind.WAIT_EVENT, "PT2H")));

    assertEquals(RunRefusal.NO_MESSAGE,
        run.refuse(new RunEvent.MessageReceived("w", null)));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(
        new RunEvent.SignalReceived("w", null, "parada.geral", Map.of())));
    assertEquals(List.of(), run.messageWaits());
    assertEquals(List.of(),
        RunSubscriptions.of(run.plan(), run.state()));
  }

  @Test
  void theStartOfTheCountIsKeptInTheState() {
    RunDriver run = RunDriver
        .started(chain(lasting("w", NodeKind.TIMER, "PT2H")));

    run.clocksStartedAt(ARRIVAL);

    Instant later = ARRIVAL.plusSeconds(3600);
    assertEquals(ARRIVAL.plusSeconds(7200),
        armedTimes(run).get(0).dueAt(later));
  }

  @Test
  void aStepThatDoesNotMoveKeepsItsClock() {
    RunDriver run = RunDriver.started(SignalGraphs.parallel(
        List.of(lasting("w", NodeKind.TIMER, "PT2H")), List.of(task("u"))))
        .clocksStartedAt(ARRIVAL);
    List<RunStepTimer> before = run.state().stepTimers();

    run.apply(complete("u"));

    assertEquals(before, run.state().stepTimers());
  }

  @Test
  void theResumedStepIsDueWhenTheRunBeforeSaid() {
    RunLevel plan = RunGraphs
        .plan(chain(lasting("w", NodeKind.WAIT_EVENT, "PT2H"), task("next")));
    Instant dueAt = Instant.parse("2026-12-24T12:00:00Z");

    RunDriver resumed = RunDriver.resumed(plan, resuming(dueAt));

    assertEquals(List.of(RunTimer.at(dueAt)), armedTimes(resumed));
    resumed.apply(due("w"));
    assertEquals(List.of("next"), resumed.refs());
  }

  @Test
  void aTimedWaitIsNotResumedWithoutItsDue() {
    RunLevel plan = RunGraphs
        .plan(chain(lasting("w", NodeKind.WAIT_EVENT, "PT2H")));

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .resume(plan, resuming(null));

    assertEquals(new InterpreterResult.Refused(RunRefusal.RESUME_DUE), result);
  }

  private static ResumeEntry resuming(Instant dueAt) {
    return new ResumeEntry("w", "token-1", 2, List.of(), Map.of(), Map.of(),
        null, dueAt, null);
  }

  @Test
  void theTimeOfTheBlockStillRunsWithoutADefinition() {
    Node old = node("w", NodeKind.TIMER).with(NodeField.DURATION, hours(2));
    RunDriver run = RunDriver.started(chain(old, task("next")));

    assertEquals(List.of(), run.state().stepTimers());
    assertEquals(RunStep.Waiting.TIME,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(hours(2), onlyOpen(run).times().duration());

    run.apply(due("w"));

    assertEquals(List.of("next"), run.refs());
  }

  @Test
  void theDeadlineInsideTheWaitStillExpiresIt() {
    Node old = node("w", NodeKind.WAIT_EVENT)
        .with(NodeField.EVENT_NAME, "pedido.aprovado")
        .with(NodeField.DEADLINE, hours(2));
    RunDriver run = RunDriver.started(chain(old, task("next")));

    run.apply(due("w"));

    assertEquals(List.of(), run.refs());
    assertEquals(List.of(Ports.EXPIRED),
        run.effect(RunEffect.StepResolved.class).exits().stream()
            .map(RunEffect.ExitTaken::id).toList());
  }

  @Test
  void aVersionPublishedBeforeIgnoresTheDefinition() {
    RunDriver run = RunDriver.started(
        RunLevel.of(chain(lasting("w", NodeKind.TIMER, "PT2H")),
            PublishedGraphs.none(), WITHOUT_FLOW_EVENTS));

    assertEquals(List.of(), run.state().stepTimers());
    assertNull(onlyOpen(run).times().timer());
  }
}
