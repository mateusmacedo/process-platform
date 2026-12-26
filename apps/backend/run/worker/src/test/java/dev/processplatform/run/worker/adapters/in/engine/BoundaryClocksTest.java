package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.at;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.run.worker.CapturedLog;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Os relógios das bordas fora do laço do workflow: o que corre com a troca da
 * ficha, o que chega tarde e o que o interpretador recusa. O disparo dentro da
 * execução está em {@link InterpreterWorkflowBoundaryTimersTest}.
 */
class BoundaryClocksTest {

  private static final String QUEUE = "boundary-clocks";
  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  private static final String LATE = "Tempo da borda venceu depois";
  private static final String PAST = "2020-01-01T10:00:00Z";
  private static final String SECRET = "segredo do cliente";

  @WorkflowInterface
  public interface Ticking {

    @WorkflowMethod
    void run();
  }

  /** Roda a ação num workflow, onde valem o logger e o relógio dele. */
  private record Clocked(Consumer<BoundaryClocks> action) implements Ticking {

    @Override
    public void run() {
      BoundaryClocks clocks = new BoundaryClocks(
          Workflow.getLogger(BoundaryClocks.class));
      clocks.identify(WorkflowRig.input(RUN, List.of()));
      action.accept(clocks);
    }
  }

  private static void inWorkflow(Consumer<BoundaryClocks> action) {
    try (TestWorkflowEnvironment environment = TestWorkflowEnvironment
        .newInstance()) {
      environment.newWorker(QUEUE).registerWorkflowImplementationFactory(
          Ticking.class, () -> new Clocked(action));
      environment.start();
      environment.getWorkflowClient().newWorkflowStub(Ticking.class,
          WorkflowOptions.newBuilder().setWorkflowId(RUN).setTaskQueue(QUEUE)
              .build())
          .run();
    }
  }

  private static RunDriver guardedBy(Node boundary) {
    return RunDriver
        .started(guarded(node("a", NodeKind.HUMAN_TASK), boundary));
  }

  private static InterpreterResult.Accepted passOf(RunDriver run) {
    return new InterpreterResult.Accepted(run.state(), run.effects());
  }

  private static RunEvent.DeadlineReached expiryOf(String token) {
    return new RunEvent.DeadlineReached("a", token, "b");
  }

  private static Instant now() {
    return Instant.ofEpochMilli(Workflow.currentTimeMillis());
  }

  /** Arma os relógios do último passo, no estado e aqui, na mesma hora. */
  private static void follow(BoundaryClocks clocks, RunDriver run) {
    clocks.follow(passOf(run), run.plan(), () -> true);
    run.clocksStartedAt(now());
  }

  /** Dispara o que já venceu, um por vez, como o laço do workflow. */
  private static List<EffectView.BoundaryTriggered> firePast(
      BoundaryClocks clocks, RunDriver run) {
    List<EffectView.BoundaryTriggered> fired = new ArrayList<>();
    while (!clocks.nearestDue(run.state()).isAfter(now())) {
      run.apply(clocks.expiry(run.state()));
      follow(clocks, run);
      clocks.reported(run.effect(RunEffect.BoundaryTriggered.class))
          .forEach(view -> fired.add((EffectView.BoundaryTriggered) view));
    }
    return fired;
  }

  private static Incidents incidents() {
    Incidents incidents = new Incidents(Workflow.getLogger(Incidents.class));
    incidents.identify(WorkflowRig.input(RUN, List.of()));
    return incidents;
  }

  private static RunEffect.NodeProblem notCalculated(String boundary) {
    return new RunEffect.NodeProblem("a", "a", "timer-not-evaluated",
        "Tempo da borda \"" + boundary + "\" não calculado. " + SECRET);
  }

  static Stream<RunRefusal> lateRefusals() {
    return Stream.of(RunRefusal.UNKNOWN_TOKEN, RunRefusal.TIMER_NOT_ARMED);
  }

  @Test
  void theClockThatWasDueWhenTheActivityLeftOnlyLeavesALine() {
    RunDriver run = guardedBy(after("b", "a", "PT1H"));
    InterpreterResult.Accepted armed = passOf(run);
    RunLevel plan = run.plan();
    InterpreterResult.Accepted left = passOf(
        run.apply(RunDriver.complete("a")));

    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> {
        clocks.follow(armed, plan, () -> true);
        Workflow.sleep(Duration.ofHours(2));
        clocks.follow(left, plan, () -> true);
      });

      assertEquals(
          List.of("Tempo da borda venceu depois de a atividade sair; nada muda"
              + " run=r-1 etapa=a ativação=token-1 borda=b operação="
              + WorkflowRig.CORRELATION),
          log.messages());
    }
  }

  @Test
  void theClockThatWasStillRunningEndsWithTheActivityInSilence() {
    RunDriver run = guardedBy(after("b", "a", "PT1H"));
    InterpreterResult.Accepted armed = passOf(run);
    RunLevel plan = run.plan();
    InterpreterResult.Accepted left = passOf(
        run.apply(RunDriver.complete("a")));
    List<Instant> due = new CopyOnWriteArrayList<>();

    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> {
        clocks.follow(armed, plan, () -> true);
        clocks.follow(left, plan, () -> true);
        if (clocks.nearestDue(armed.state()) != null) {
          due.add(clocks.nearestDue(armed.state()));
        }
      });

      assertEquals(List.of(), log.messages());
      assertEquals(List.of(), due);
    }
  }

  @Test
  void theReopenedActivityKeepsTheInstantThatWasSet() {
    RunDriver run = guardedBy(after("b", "a", "PT1H"));
    InterpreterResult.Accepted armed = passOf(run);
    RunLevel plan = run.plan();
    InterpreterResult.Accepted reopened = passOf(
        run.apply(new RunEvent.Reopen("a", TOKEN)));
    List<Instant> due = new CopyOnWriteArrayList<>();

    inWorkflow(clocks -> {
      clocks.follow(armed, plan, () -> true);
      due.add(clocks.nearestDue(armed.state()));
      Workflow.sleep(Duration.ofMinutes(10));
      clocks.follow(reopened, plan, () -> true);
      due.add(clocks.nearestDue(reopened.state()));
    });

    assertEquals(2, due.size());
    assertEquals(due.getFirst(), due.getLast());
  }

  @ParameterizedTest
  @MethodSource("lateRefusals")
  void theRefusalOfAnActivityThatLeftIsTheExpectedEndOfARace(
      RunRefusal refusal) {
    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> clocks.refuse(expiryOf(TOKEN), refusal));

      assertEquals(1, log.messagesStartingWith(LATE).size());
      assertEquals(1, log.messages().size());
    }
  }

  @Test
  void theOtherRefusalsSayTheReasonAndStopTheClock() {
    RunDriver run = guardedBy(after("b", "a", "PT1H"));
    InterpreterResult.Accepted armed = passOf(run);
    RunLevel plan = run.plan();
    List<String> due = new CopyOnWriteArrayList<>();

    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> {
        clocks.follow(armed, plan, () -> true);
        due.add(clocks.expiry(armed.state()).exception());
        clocks.refuse(clocks.expiry(armed.state()), RunRefusal.NOT_ACTIONABLE);
        due.add(String.valueOf(clocks.nearestDue(armed.state())));
      });

      assertEquals(List.of("b", "null"), due);
      assertEquals(
          List.of("Tempo da borda recusado pelo interpretador; ela não dispara"
              + " run=r-1 etapa=a ativação=token-1 borda=b gatilho=timer"
              + " motivo=" + RunRefusal.NOT_ACTIONABLE.code() + " operação="
              + WorkflowRig.CORRELATION),
          log.messages());
    }
  }

  @Test
  void theDateAlreadyPastSaysSoWhenItArms() {
    RunDriver run = guardedBy(at("b", "a", PAST));
    InterpreterResult.Accepted armed = passOf(run);
    RunLevel plan = run.plan();

    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> clocks.follow(armed, plan, () -> true));

      assertEquals(
          List.of("Tempo da borda já passado ao armar; ela dispara agora"
              + " run=r-1 etapa=a ativação=token-1 borda=b previsto=" + PAST
              + " operação=" + WorkflowRig.CORRELATION),
          log.messages());
    }
  }

  /** NOTE: a espera dentro do workflow faz o papel do worker parado. */
  @Test
  void theOccurrencesLeftBehindFireInOrderAndLeaveOneLine() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "a", "R5/PT1H")));
    List<Instant> start = new CopyOnWriteArrayList<>();
    List<Instant> next = new CopyOnWriteArrayList<>();
    List<EffectView.BoundaryTriggered> fired = new CopyOnWriteArrayList<>();

    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> {
        start.add(now());
        follow(clocks, run);
        Workflow.sleep(Duration.ofMinutes(210));
        fired.addAll(firePast(clocks, run));
        next.add(clocks.nearestDue(run.state()));
      });

      Instant first = start.getFirst();
      assertEquals(List.of(1, 2, 3), fired.stream()
          .map(EffectView.BoundaryTriggered::occurrence).toList());
      assertEquals(
          Stream.of(1, 2, 3)
              .map(hours -> first.plus(Duration.ofHours(hours)).toString())
              .toList(),
          fired.stream().map(EffectView.BoundaryTriggered::dueAt).toList());
      assertEquals(List.of(first.plus(Duration.ofHours(4))), next);
      assertEquals(
          List.of("Ocorrências da borda vencidas ao armar; elas disparam"
              + " agora, em ordem run=r-1 etapa=a ativação=token-1 borda=b"
              + " ocorrência=2 vencidas=2 previsto="
              + first.plus(Duration.ofHours(2)) + " operação="
              + WorkflowRig.CORRELATION),
          log.messages());
    }
  }

  @Test
  void nearTheLimitOnlyTheRepetitionStopsAndOnlyOneIncidentOpens() {
    RunDriver run = RunDriver.started(guarded(
        node("a", NodeKind.HUMAN_TASK),
        nonInterrupting(every("ciclo", "a", "R/PT1H")),
        after("prazo", "a", "PT3H")));
    List<EffectView> opened = new CopyOnWriteArrayList<>();
    List<EffectView> again = new CopyOnWriteArrayList<>();
    List<Duration> left = new CopyOnWriteArrayList<>();

    inWorkflow(clocks -> {
      follow(clocks, run);
      Incidents incidents = incidents();
      List<RunOpenStep> open = new RunInterpreter().openSteps(run.plan(),
          run.state());
      left.add(Duration.between(now(), clocks.nearestDue(run.state())));
      opened.addAll(clocks.holdCycles("o motivo", run.state(), open,
          incidents));
      again.addAll(clocks.holdCycles("o motivo", run.state(), open,
          incidents));
      left.add(Duration.between(now(), clocks.nearestDue(run.state())));
    });

    assertEquals(List.of(Duration.ofHours(1), Duration.ofHours(3)), left);
    EffectView.IncidentOpened incident = (EffectView.IncidentOpened) opened
        .getFirst();
    assertEquals("history-limit", incident.cause());
    assertEquals("boundary-incident-1", incident.activation());
    assertEquals(List.of(), again);
  }

  @Test
  void withoutARepetitionToStopNoIncidentOpensNearTheLimit() {
    RunDriver run = guardedBy(every("b", "a", "R/PT1H"));
    List<EffectView> opened = new CopyOnWriteArrayList<>();
    List<Instant> due = new CopyOnWriteArrayList<>();

    inWorkflow(clocks -> {
      follow(clocks, run);
      opened.addAll(clocks.holdCycles("o motivo", run.state(),
          new RunInterpreter().openSteps(run.plan(), run.state()),
          incidents()));
      due.add(clocks.nearestDue(run.state()));
    });

    assertEquals(List.of(), opened);
    assertNotNull(due.getFirst());
  }

  @Test
  void theRepetitionNotCalculatedStopsInAnIncidentWithoutTheValue() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "a", "R/PT1H")));
    List<EffectView> stopped = new CopyOnWriteArrayList<>();
    List<EffectView> others = new CopyOnWriteArrayList<>();

    try (CapturedLog log = CapturedLog.of(BoundaryClocks.class)) {
      inWorkflow(clocks -> {
        Incidents incidents = incidents();
        List<RunOpenStep> open = new RunInterpreter().openSteps(run.plan(),
            run.state());
        stopped.addAll(clocks.stopped(notCalculated("b"), run.plan(), open,
            incidents));
        others.addAll(clocks.stopped(notCalculated("b"), run.plan(),
            List.of(), incidents));
        others.addAll(clocks.stopped(notCalculated("outra"), run.plan(), open,
            incidents));
        others.addAll(clocks.stopped(
            new RunEffect.NodeProblem("a", "a", "expression-failed", "x"),
            run.plan(), open, incidents));
      });

      assertEquals(1, stopped.size());
      assertEquals(List.of(), others);
      assertEquals(List.of(
          "Repetição da borda não calculada; ela para num incidente e a"
              + " atividade segue run=r-1 etapa=a ativação=boundary-incident-1"
              + " borda=b origem=timer-not-evaluated operação="
              + WorkflowRig.CORRELATION,
          "Repetição da borda não calculada numa atividade que já saiu; nada"
              + " muda run=r-1 etapa=a borda=b operação="
              + WorkflowRig.CORRELATION),
          log.messages());
      assertFalse(stopped.toString().contains(SECRET));
    }
  }

  @Test
  void theClocksGoOnFromWhereTheyWereInTheNextHistory() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "a", "R5/PT1H")));
    List<Instant> due = new CopyOnWriteArrayList<>();
    List<EffectView> shown = new CopyOnWriteArrayList<>();
    List<List<RunContinuation.ArmedClock>> carried = new CopyOnWriteArrayList<>();

    inWorkflow(clocks -> {
      follow(clocks, run);
      Workflow.sleep(Duration.ofMinutes(90));
      firePast(clocks, run);
      due.add(clocks.nearestDue(run.state()));
      carried.add(clocks.carried());
      BoundaryClocks next = new BoundaryClocks(
          Workflow.getLogger(BoundaryClocks.class));
      next.restore(clocks.carried(), run.plan(), run.state());
      due.add(next.nearestDue(run.state()));
      carried.add(next.carried());
      shown.addAll(next.withArmed(List.of(), run.plan(), run.state(),
          () -> true));
    });

    assertEquals(due.getFirst(), due.getLast());
    assertEquals(carried.getFirst(), carried.getLast());
    assertEquals(2, carried.getFirst().getFirst().cycle().occurrence());
    assertTrue(carried.getFirst().getFirst().repeats());
    assertEquals(List.of(), shown);
  }

  @Test
  void withoutTheMarkerNothingArmsAndNothingIsReported() {
    RunDriver run = RunDriver
        .started(guarded(task("a"), after("b", "a", "PT1H")));
    InterpreterResult.Accepted armed = passOf(run);
    RunLevel plan = run.plan();
    List<EffectView> views = new CopyOnWriteArrayList<>();
    List<Boolean> first = new CopyOnWriteArrayList<>();

    inWorkflow(clocks -> {
      clocks.follow(armed, plan, () -> false);
      first.add(clocks.expireBefore(armed.state(), null));
      views.addAll(clocks.withArmed(List.of(), plan, armed.state(),
          () -> false));
      views.addAll(clocks.reported(new RunEffect.BoundaryTriggered("a", TOKEN,
          "a", "b", "b", EventDefinition.Type.TIMER, true, List.of(), 0)));
    });

    assertEquals(List.of(false), first);
    assertEquals(List.of(), views);
  }
}
