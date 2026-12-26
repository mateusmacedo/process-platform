package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.at;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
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
