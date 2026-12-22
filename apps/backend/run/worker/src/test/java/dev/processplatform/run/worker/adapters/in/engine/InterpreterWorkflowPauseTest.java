package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.InterpreterWorkflowTest.complete;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneReached;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneSettled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A pausa em duas fases (ADR 0043): no pedido, as decisões são recusadas; o
 * trabalho em curso (a resposta do marco, o vencimento e o sinal) é aplicado,
 * e o que ele abriria fica no portão; a pausa só é informada no ponto seguro,
 * e a retomada solta o portão na ordem.
 */
class InterpreterWorkflowPauseTest {

  private static final String MILESTONE = "Em análise";
  private static final String SECOND = "Em conferência";
  private static final String PAID = "pago";

  private static MilestoneAnswer applied(String eventId, String milestone) {
    return new MilestoneAnswer(eventId, milestone, "applied", "col-1", null);
  }

  private static SignalInput signal(String id, String activation) {
    return new SignalInput(id, "evt-" + id, activation, PAID);
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  /**
   * O que o workflow mandou, na ordem: a causa de cada projeção e a chave de
   * cada estado do motor.
   */
  private static List<String> callsOf(WorkflowRig rig) {
    List<String> calls = new ArrayList<>();
    for (Object call : rig.activities().calls()) {
      if (call instanceof Projection projection) {
        calls.add("project " + projection.cause());
      } else if (call instanceof EngineResult result) {
        calls.add("result " + result.key());
      }
    }
    return calls;
  }

  private static <T extends EffectView> T effectOf(Class<T> type, String step,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      boolean found = type.isInstance(effect)
          && step.equals(stepOf(effect));
      if (found) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("a projeção não tem " + type.getSimpleName()
        + " de " + step);
  }

  private static String stepOf(EffectView effect) {
    return switch (effect) {
      case StepOpened opened -> opened.step();
      case MilestoneReached reached -> reached.step();
      case SignalWaitStarted wait -> wait.step();
      default -> null;
    };
  }

  /** Dois ramos: a tarefa "t" e a tarefa "ma", ligada ao marco. */
  private static Graph personBesideAMilestone() {
    Node marked = task("ma").with(NodeField.MILESTONE, MILESTONE);
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("t"), marked, node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "t"), link("p", "b", "ma"),
            link("t", "j"), link("ma", "j"), link("j", "e")));
  }

  /**
   * Dois ramos: "tb" leva a "mc", ligada ao segundo marco, e "ma" é ligada
   * ao primeiro; concluída "tb", os dois marcos esperam o {@code board}.
   */
  private static Graph twoMilestones() {
    Node first = task("ma").with(NodeField.MILESTONE, MILESTONE);
    Node second = task("mc").with(NodeField.MILESTONE, SECOND);
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("tb"), second, first, node("j", NodeKind.PARALLEL_JOIN),
            end("e")),
        List.of(link("s", "p"), link("p", "a", "tb"), link("tb", "mc"),
            link("p", "b", "ma"), link("mc", "j"), link("ma", "j"),
            link("j", "e")));
  }

  /** A tarefa "h" vence em 1 h e segue para "late"; concluída, para "done". */
  private static Graph expiringTask() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        RunGraphs.hours(1));
    return graph(
        List.of(node("s", NodeKind.START), human, task("done"), task("late"),
            end("e")),
        List.of(link("s", "h"), link("h", "done"), link("h", "expired", "late"),
            link("done", "e"), link("late", "e")));
  }

  /** A tarefa "h" vence em 1 h direto para o Fim. */
  private static Graph expiringToTheEnd() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        RunGraphs.hours(1));
    return graph(
        List.of(node("s", NodeKind.START), human, task("done"), end("e"),
            end("late")),
        List.of(link("s", "h"), link("h", "done"), link("h", "expired", "late"),
            link("done", "e")));
  }

  private static Node paidWait(String id) {
    return node(id, NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME, PAID);
  }

  /** A espera pelo pagamento, que segue para "after". */
  private static Graph waitFlow() {
    return graph(
        List.of(node("s", NodeKind.START), paidWait("w"), task("after"),
            end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "after"),
            link("after", "e")));
  }

  /** Duas esperas pelo pagamento em ramos paralelos. */
  private static Graph twoWaits() {
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            paidWait("w1"), paidWait("w2"), task("after1"), task("after2"),
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "w1"), link("p", "b", "w2"),
            link("w1", Ports.RECEIVED, "after1"),
            link("w2", Ports.RECEIVED, "after2"), link("after1", "j"),
            link("after2", "j"), link("j", "e")));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code pause-gates} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void aRunWithTwoBranchesInProgressPausesOnlyAtTheSafePoint() {
    try (WorkflowRig rig = WorkflowRig.of(personBesideAMilestone())) {
      RunWorkflow workflow = rig.start("r-pause", List.of(MILESTONE));
      Projection first = rig.activities().nextProjection();
      StepOpened t = effectOf(StepOpened.class, "t", first);

      WorkflowRig.pauseAndAwait(workflow);
      String refused = refusalOf(
          () -> workflow.decide(complete("e-early", t.activation(), "t")));
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();
      EngineResult paused = rig.activities().nextResult();
      workflow.resume();
      EngineResult running = rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();
      StepOpened ma = assertInstanceOf(StepOpened.class,
          released.effects().get(0));
      workflow.decide(complete("e-t", t.activation(), "t"));
      workflow.decide(complete("e-ma", ma.activation(), "ma"));
      RunView done = rig.stub("r-pause").getResult(RunView.class);

      assertEquals(new MilestoneReached("milestone-1", "ma", "ma", MILESTONE),
          effectOf(MilestoneReached.class, "ma", first));
      assertEquals(Decisions.RUN_PAUSED, refused);
      assertEquals(List.of(new MilestoneSettled("milestone-1", MILESTONE,
          "applied", "col-1", null)), settled.effects());
      assertEquals(EngineResult.PAUSED, paused.state());
      assertEquals(EngineResult.RUNNING, running.state());
      assertEquals(1, released.effects().size());
      assertEquals("ma", ma.step());
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(List.of("project evt-start", "project e-applied",
          "result r-pause/paused-1", "result r-pause/running-2",
          "project r-pause/released-1", "project e-t", "project e-ma"),
          callsOf(rig));
      rig.recordHistory("r-pause", "pause-gates");
    }
  }

  @Test
  void thePauseWaitsForEveryRequestedMilestoneBeforeTheSafePoint() {
    try (WorkflowRig rig = WorkflowRig.of(twoMilestones())) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE, SECOND));
      StepOpened tb = effectOf(StepOpened.class, "tb",
          rig.activities().nextProjection());
      workflow.decide(complete("e-tb", tb.activation(), "tb"));
      Projection decided = rig.activities().nextProjection();

      workflow.pause();
      workflow.milestoneAnswered(applied("e-applied-1", MILESTONE));
      Projection settledFirst = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied-2", SECOND));
      Projection settledSecond = rig.activities().nextProjection();
      rig.activities().nextResult();
      workflow.resume();
      rig.activities().nextResult();
      Projection releasedFirst = rig.activities().nextProjection();
      Projection releasedSecond = rig.activities().nextProjection();

      assertEquals(new MilestoneReached("milestone-2", "mc", "mc", SECOND),
          effectOf(MilestoneReached.class, "mc", decided));
      assertEquals(List.of(new MilestoneSettled("milestone-1", MILESTONE,
          "applied", "col-1", null)), settledFirst.effects());
      assertEquals(List.of(new MilestoneSettled("milestone-2", SECOND,
          "applied", "col-1", null)), settledSecond.effects());
      assertEquals("ma", assertInstanceOf(StepOpened.class,
          releasedFirst.effects().get(0)).step());
      assertEquals("mc", assertInstanceOf(StepOpened.class,
          releasedSecond.effects().get(0)).step());
      assertEquals(List.of("project evt-start", "project e-tb",
          "project e-applied-1", "project e-applied-2", "result r-1/paused-1",
          "result r-1/running-2", "project r-1/released-1",
          "project r-1/released-2"), callsOf(rig));
    }
  }

  @Test
  void aDeadlineThatPassesInThePauseExpiresTheTaskAndHoldsTheExpiredPath() {
    try (WorkflowRig rig = WorkflowRig.of(expiringTask())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened h = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      workflow.pause();
      rig.activities().nextResult();

      rig.environment().sleep(Duration.ofHours(2));
      Projection expired = rig.activities().nextProjection();
      String refused = refusalOf(
          () -> workflow.decide(complete("e-1", h.activation(), "h")));
      workflow.resume();
      rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();

      String expiry = "r-1/expired-" + h.activation();
      assertEquals(expiry, expired.cause());
      assertEquals(List.of(new StepWithdrawn(h.activation(), "h", "h",
          InterpreterWorkflow.EXPIRED)), expired.effects());
      assertEquals(Decisions.RUN_PAUSED, refused);
      assertEquals("late", assertInstanceOf(StepOpened.class,
          released.effects().get(0)).step());
      assertEquals(List.of("project evt-start", "result r-1/paused-1",
          "project " + expiry, "result r-1/running-2",
          "project r-1/released-1"), callsOf(rig));
    }
  }

  @Test
  void aDeadlineThatLeadsToTheEndInThePauseClosesTheRunOnTheResumption() {
    try (WorkflowRig rig = WorkflowRig.of(expiringToTheEnd())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();

      rig.environment().sleep(Duration.ofHours(2));
      Projection expired = rig.activities().nextProjection();
      workflow.resume();
      EngineResult running = rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();
      RunView done = rig.stub("r-1").getResult(RunView.class);

      assertInstanceOf(StepWithdrawn.class, expired.effects().get(0));
      assertEquals(1, expired.effects().size());
      assertEquals(EngineResult.RUNNING, running.state());
      assertInstanceOf(EffectView.Finished.class, released.effects().get(0));
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void aSignalInThePauseIsAppliedAndWhatItOpensWaitsAtTheGate() {
    try (WorkflowRig rig = WorkflowRig.of(waitFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      SignalWaitStarted wait = assertInstanceOf(SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));
      workflow.pause();
      rig.activities().nextResult();

      workflow.signal(signal("k-1", wait.activation()));
      Projection delivered = rig.activities().nextProjection();
      String late = refusalOf(
          () -> workflow.signal(signal("k-2", wait.activation())));
      workflow.resume();
      rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();

      assertEquals("evt-k-1", delivered.cause());
      assertEquals(List.of(new DecisionTaken(wait.activation(), "w", "w",
          List.of(Ports.RECEIVED))), delivered.effects());
      assertEquals(SignalInput.ACTIVATION_NOT_WAITING, late);
      assertEquals("after", assertInstanceOf(StepOpened.class,
          released.effects().get(0)).step());
      assertEquals(List.of("project evt-start", "result r-1/paused-1",
          "project evt-k-1", "result r-1/running-2", "project r-1/released-1"),
          callsOf(rig));
    }
  }

  @Test
  void whatArrivesBeforeTheReleaseWaitsBehindTheGate() {
    try (WorkflowRig rig = WorkflowRig.of(twoWaits(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      Projection first = rig.activities().nextProjection();
      SignalWaitStarted w1 = effectOf(SignalWaitStarted.class, "w1", first);
      SignalWaitStarted w2 = effectOf(SignalWaitStarted.class, "w2", first);
      workflow.pause();
      rig.activities().nextResult();

      rig.activities().holdProjections();
      workflow.signal(signal("k-1", w1.activation()));
      rig.activities().awaitProjectionHeld();
      workflow.signal(signal("k-2", w2.activation()));
      workflow.resume();
      assertFalse(workflow.view().paused());
      rig.activities().releaseProjections();
      rig.activities().nextProjection();
      Projection secondSignal = rig.activities().nextProjection();
      rig.activities().nextResult();
      Projection releasedFirst = rig.activities().nextProjection();
      Projection releasedSecond = rig.activities().nextProjection();

      assertEquals(List.of(new DecisionTaken(w2.activation(), "w2", "w2",
          List.of(Ports.RECEIVED))), secondSignal.effects());
      assertEquals("after1", assertInstanceOf(StepOpened.class,
          releasedFirst.effects().get(0)).step());
      assertEquals("after2", assertInstanceOf(StepOpened.class,
          releasedSecond.effects().get(0)).step());
      assertEquals(List.of("project evt-start", "result r-1/paused-1",
          "project evt-k-1", "project evt-k-2", "result r-1/running-2",
          "project r-1/released-1", "project r-1/released-2"), callsOf(rig));
    }
  }

  @Test
  void anAnswerWithoutAWaitInThePauseChangesNothing() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(List.of(node("s", NodeKind.START), marked, end("e")),
        List.of(link("s", "t"), link("t", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();

      workflow.milestoneAnswered(applied("e-late", MILESTONE));
      workflow.resume();
      rig.activities().nextResult();

      assertEquals(List.of("project evt-start", "project e-applied",
          "result r-1/paused-1", "result r-1/running-2"), callsOf(rig));
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void cancellingInThePauseDropsWhatWaitsAtTheGate() {
    try (WorkflowRig rig = WorkflowRig.of(expiringTask())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(Duration.ofHours(2));
      rig.activities().nextProjection();

      rig.stub("r-1").cancel();
      EngineResult cancelled = rig.activities().nextResult();

      WorkflowStub run = rig.stub("r-1");
      assertEquals(EngineResult.CANCELLED, cancelled.closingCause());
      assertThrows(WorkflowFailedException.class,
          () -> run.getResult(RunView.class));
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }
}
