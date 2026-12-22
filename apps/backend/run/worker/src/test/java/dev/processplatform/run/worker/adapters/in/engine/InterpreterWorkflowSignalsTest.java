package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A espera por evento da semântica 2 (ADR 0043): espera o sinal, sem tarefa,
 * pelo update {@code signal}, com o validador, a pausa, o prazo e as recusas.
 */
class InterpreterWorkflowSignalsTest {

  private static final String PAID = "pago";
  private static final String NOT_WAITING = SignalInput.ACTIVATION_NOT_WAITING;

  private static SignalInput signal(String id, String activation,
      String eventName) {
    return new SignalInput(id, "evt-" + id, activation, eventName);
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  private static Node paidWait(String id) {
    return node(id, NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME, PAID)
        .with(NodeField.DEADLINE, RunGraphs.hours(2));
  }

  /**
   * A espera pelo pagamento: o recebido segue para "after"; o vencido, para
   * "late".
   */
  private static Graph waitFlow() {
    return graph(
        List.of(node("s", NodeKind.START), paidWait("w"), task("after"),
            task("late"), end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "after"),
            link("w", Ports.EXPIRED, "late"), link("after", "e"),
            link("late", "e")));
  }

  /**
   * Dois ramos: a tarefa "t" e o subprocesso "sp" com a espera por evento,
   * preso à exceção interruptiva "x", que segue para "after" ou, com
   * {@code endsOnException}, para o Fim.
   */
  private static Graph interruptibleWait(boolean endsOnException) {
    Graph inner = graph(
        List.of(node("is", NodeKind.START),
            node("w", NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME, PAID),
            end("ie")),
        List.of(link("is", "w"), link("w", Ports.RECEIVED, "ie")));
    String afterException = endsOnException ? "e3" : "after";
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("t"), RunGraphs.subprocess("sp", inner),
            RunGraphs.exception("x", "sp"), task("after"), end("e1"),
            end("e2"), end("e3")),
        List.of(link("s", "p"), link("p", "a", "t"), link("p", "b", "sp"),
            link("t", "e1"), link("sp", "e2"), link("x", afterException),
            link("after", "e3")));
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (type.isInstance(effect)) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("a projeção não tem " + type.getSimpleName());
  }

  private static DecisionInput raiseOnTheSubprocess(String eventId) {
    return new DecisionInput(eventId, "r-1.sp", null, "sp",
        DecisionInput.RAISE, List.of(), Map.of(), null, "x");
  }

  /**
   * NOTE: o histórico deste cenário é o {@code signals} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theWaitOfTheCurrentSemanticsReceivesTheSignalWithoutATask() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow(), Semantics.CURRENT)) {
      Instant before = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());
      RunWorkflow workflow = rig.start("r-signal", List.of());
      Projection first = rig.activities().nextProjection();
      Instant after = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          first.effects().get(0));

      workflow.signal(new SignalInput("k-1", "evt-s1", wait.activation(),
          PAID));
      Projection delivered = rig.activities().nextProjection();
      StepOpened next = assertInstanceOf(StepOpened.class,
          delivered.effects().get(1));
      workflow.decide(
          InterpreterWorkflowTest.complete("e-1", next.activation(), "after"));
      RunView done = rig.stub("r-signal").getResult(RunView.class);

      assertEquals(1, first.effects().size());
      assertEquals("w", wait.step());
      assertEquals(PAID, wait.eventName());
      Instant due = Instant.parse(wait.dueAt());
      assertFalse(due.isBefore(before.plus(Duration.ofHours(2))));
      assertFalse(due.isAfter(after.plus(Duration.ofHours(2))));
      assertEquals("evt-s1", delivered.cause());
      assertEquals(new DecisionTaken(wait.activation(), "w", "w",
          List.of(Ports.RECEIVED)), delivered.effects().get(0));
      assertEquals("after", next.step());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory("r-signal", "signals");
    }
  }

  @Test
  void aSignalThatTheWaitDoesNotAwaitIsRefusedByTheValidator() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));

      String unknown = refusalOf(
          () -> workflow.signal(signal("k-1", "token-99", PAID)));
      String otherEvent = refusalOf(
          () -> workflow.signal(signal("k-2", wait.activation(), "outro")));
      workflow.signal(signal("k-3", wait.activation(), PAID));
      StepOpened next = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      String late = refusalOf(
          () -> workflow.signal(signal("k-4", wait.activation(), PAID)));
      String task = refusalOf(
          () -> workflow.signal(signal("k-5", next.activation(), PAID)));

      assertEquals(NOT_WAITING, unknown);
      assertEquals(NOT_WAITING, otherEvent);
      assertEquals(NOT_WAITING, late);
      assertEquals(NOT_WAITING, task);
    }
  }

  /** No histórico gravado antes do {@code pause-gates}. */
  @Test
  void aSignalDuringThePauseIsHeldAndAppliedOnTheResumption() {
    try (WorkflowRig rig = WorkflowRig.beforePauseGates(waitFlow(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));
      workflow.pause();
      rig.activities().nextResult();

      workflow.signal(signal("k-1", wait.activation(), PAID));
      String second = refusalOf(
          () -> workflow.signal(signal("k-2", wait.activation(), PAID)));
      List<String> openWhilePaused = workflow.view().openSteps();
      workflow.resume();
      EngineResult resumed = rig.activities().nextResult();
      Projection delivered = rig.activities().nextProjection();

      assertEquals(NOT_WAITING, second);
      assertEquals(List.of("w"), openWhilePaused);
      assertEquals(EngineResult.RUNNING, resumed.state());
      assertEquals("evt-k-1", delivered.cause());
      assertEquals(new DecisionTaken(wait.activation(), "w", "w",
          List.of(Ports.RECEIVED)), delivered.effects().get(0));
    }
  }

  @Test
  void theWaitExpiresByItsDeadlineThroughTheExpiredExit() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));

      rig.environment().sleep(Duration.ofHours(3));
      Projection expired = rig.activities().nextProjection();
      String late = refusalOf(
          () -> workflow.signal(signal("k-1", wait.activation(), PAID)));

      assertEquals("r-1/expired-" + wait.activation(), expired.cause());
      assertEquals(new DecisionTaken(wait.activation(), "w", "w",
          List.of(Ports.EXPIRED)), expired.effects().get(0));
      assertEquals("late", assertInstanceOf(StepOpened.class,
          expired.effects().get(1)).step());
      assertEquals(NOT_WAITING, late);
    }
  }

  @Test
  void aWaitWithoutEventNorDeadlineTakesAnyEvent() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), node("w", NodeKind.WAIT_EVENT),
            task("after"), end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "after"),
            link("after", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));

      workflow.signal(signal("k-1", wait.activation(), "qualquer"));
      Projection delivered = rig.activities().nextProjection();

      assertNull(wait.eventName());
      assertNull(wait.dueAt());
      assertEquals(new DecisionTaken(wait.activation(), "w", "w",
          List.of(Ports.RECEIVED)), delivered.effects().get(0));
    }
  }

  @Test
  void theWaitOfTheFirstSemanticsStillOpensATaskForAPerson() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));

      String refused = refusalOf(
          () -> workflow.signal(signal("k-1", opened.activation(), PAID)));

      assertEquals("wait-event", opened.form().kind());
      assertNull(opened.dueAt());
      assertEquals(NOT_WAITING, refused);
    }
  }

  @Test
  void aSignalBeforeTheVersionLoadsIsRefused() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow(), Semantics.CURRENT)) {
      rig.activities().holdLoads();
      RunWorkflow workflow = rig.start("r-1", List.of());

      String refused = refusalOf(
          () -> workflow.signal(signal("k-1", "token-1", PAID)));
      rig.activities().releaseLoads();

      assertEquals(NOT_WAITING, refused);
    }
  }

  @Test
  void aSignalWhileTheLastStepEndsTheRunIsRefusedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));
      workflow.signal(signal("k-1", wait.activation(), PAID));
      StepOpened next = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      rig.activities().holdProjections();
      workflow.decide(
          InterpreterWorkflowTest.complete("e-1", next.activation(), "after"));
      rig.activities().awaitProjectionHeld();

      String closed = refusalOf(
          () -> workflow.signal(signal("k-2", wait.activation(), PAID)));
      rig.activities().releaseProjections();

      assertEquals(SignalInput.RUN_CLOSED, closed);
    }
  }

  @Test
  void aSignalForAWaitThatAnEarlierStepClosedIsRejectedByTheWorkflow() {
    Graph drawing = interruptibleWait(false);
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      Projection first = rig.activities().nextProjection();
      SignalWaitStarted inside = effectOf(SignalWaitStarted.class, first);
      StepOpened branch = effectOf(StepOpened.class, first);
      rig.activities().holdProjections();
      workflow.decide(
          InterpreterWorkflowTest.complete("e-t", branch.activation(), "t"));
      rig.activities().awaitProjectionHeld();

      workflow.decide(raiseOnTheSubprocess("e-x"));
      workflow.signal(signal("k-1", inside.activation(), PAID));
      rig.activities().releaseProjections();
      rig.activities().nextProjection();
      Projection interrupted = rig.activities().nextProjection();
      SignalRejection rejected = rig.activities().nextSignalRejection();

      assertEquals("sp/w", inside.step());
      assertEquals(PAID, inside.eventName());
      assertEquals(new EffectView.StepWithdrawn(inside.activation(), "sp/w",
          "w", InterpreterWorkflow.INTERRUPTED),
          interrupted.effects().get(0));
      assertEquals(new SignalRejection(WorkflowRig.WORKSPACE, "r-1",
          inside.activation(), PAID, "k-1", NOT_WAITING, "evt-k-1",
          WorkflowRig.CORRELATION), rejected);
    }
  }

  @Test
  void aSignalOnItsWayWhenTheRunEndsIsRejectedAsClosed() {
    Graph drawing = interruptibleWait(true);
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      Projection first = rig.activities().nextProjection();
      SignalWaitStarted inside = effectOf(SignalWaitStarted.class, first);
      StepOpened branch = effectOf(StepOpened.class, first);
      rig.activities().holdProjections();
      workflow.decide(
          InterpreterWorkflowTest.complete("e-t", branch.activation(), "t"));
      rig.activities().awaitProjectionHeld();

      workflow.decide(raiseOnTheSubprocess("e-x"));
      workflow.signal(signal("k-1", inside.activation(), PAID));
      rig.activities().releaseProjections();
      RunView done = rig.stub("r-1").getResult(RunView.class);
      SignalRejection rejected = rig.activities().nextSignalRejection();

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(SignalInput.RUN_CLOSED, rejected.reason());
      assertEquals("k-1", rejected.signalId());
    }
  }

  /** No histórico gravado antes do {@code pause-gates}. */
  @Test
  void aSignalHeldInThePauseWhenTheRunIsCancelledIsRejectedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.beforePauseGates(waitFlow(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));
      workflow.pause();
      rig.activities().nextResult();
      workflow.signal(signal("k-1", wait.activation(), PAID));

      rig.stub("r-1").cancel();
      EngineResult cancelled = rig.activities().nextResult();
      SignalRejection rejected = rig.activities().nextSignalRejection();

      assertEquals(EngineResult.CANCELLED, cancelled.closingCause());
      assertEquals(SignalInput.RUN_CLOSED, rejected.reason());
      assertEquals("evt-k-1", rejected.cause());
    }
  }
}
