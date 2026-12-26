package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildClosed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/**
 * O recomeço do histórico entre mãe e filha: a filha que recomeça continua
 * filha, e a mãe espera a filha aberta para recomeçar.
 */
class InterpreterWorkflowRenewedChildrenTest {

  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);
  private static final String MOTHER = "r-1";
  private static final String CALLING = "token-1";
  private static final String CHILD = MOTHER + "." + CALLING;
  private static final String WAITING = "Recomeço do histórico à espera";
  private static final Duration LINE_WITHIN = Duration.ofSeconds(10);

  private static Graph payment() {
    return sequence(RunGraphs.withFields(task("pagar"),
        RunGraphs.field("valor", "number").withKey("valor")));
  }

  private static WorkflowRig rigOfTheMother() {
    Node subprocess = RunGraphs.subprocess("sp", payment())
        .with(NodeField.CALLED, CALLED).with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "total", "etapas.pagar.valor")));
    WorkflowRig rig = WorkflowRig
        .renewable(sequence(subprocess, task("after")));
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(WorkflowRig.document(payment()), List.of(),
            Semantics.CURRENT.number()));
    return rig;
  }

  /** Começa a mãe e espera a filha parar na tarefa "pagar". */
  private static StepOpened childWaiting(WorkflowRig rig) {
    rig.start(MOTHER, List.of());
    rig.activities().nextProjectionOf(MOTHER);
    return openedAt("pagar", rig.activities().nextProjectionOf(CHILD));
  }

  private static DecisionInput decision(String runId, StepOpened step,
      Map<String, Object> values) {
    return new DecisionInput("e-" + runId + "." + step.activation(),
        runId + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), values, null, null);
  }

  private static void awaitLine(CapturedLog log, String start) {
    Instant deadline = Instant.now().plus(LINE_WITHIN);
    while (log.messagesStartingWith(start).isEmpty()) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError("a linha não saiu: " + start);
      }
      Thread.onSpinWait();
    }
  }

  @Test
  void theRenewedChildGivesItsEndToTheMotherOnce() {
    try (WorkflowRig rig = rigOfTheMother()) {
      StepOpened pay = childWaiting(rig);
      rig.renew(CHILD);
      rig.current(CHILD).decide(decision(CHILD, pay, Map.of("valor", 30.0)));
      Projection closed = rig.activities().nextProjectionOf(MOTHER);
      rig.current(MOTHER)
          .decide(decision(MOTHER, openedAt("after", closed), Map.of()));
      RunView done = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(
          List.of(new ChildClosed(CALLING, CHILD, "completed")),
          Projected.effectsOf(ChildClosed.class, closed));
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(Map.of("total", 30.0), done.data().get("sp"));
      assertEquals(2, rig.activities().loadsOf(CHILD));
      assertEquals(1, rig.activities().loadsOf(MOTHER));
    }
  }

  @Test
  void theMotherPausesAndResumesTheRenewedChild() {
    try (WorkflowRig rig = rigOfTheMother()) {
      childWaiting(rig);
      rig.renew(CHILD);
      rig.current(MOTHER).pause();
      EngineResult child = rig.activities().nextResultOf(CHILD);
      EngineResult mother = rig.activities().nextResultOf(MOTHER);
      rig.current(MOTHER).resume();
      EngineResult resumed = rig.activities().nextResultOf(CHILD);

      assertEquals(EngineResult.PAUSED, child.state());
      assertEquals(EngineResult.PAUSED, mother.state());
      assertEquals(EngineResult.RUNNING, resumed.state());
    }
  }

  @Test
  void theCancelledMotherCancelsTheRenewedChild() {
    try (WorkflowRig rig = rigOfTheMother()) {
      childWaiting(rig);
      rig.renewAndLoad(CHILD);
      rig.stub(MOTHER).cancel();
      EngineResult child = rig.activities().nextResultOf(CHILD);
      Projection children = rig.activities().nextProjectionOf(MOTHER);

      assertEquals(EngineResult.CANCELLED, child.closingCause());
      assertEquals(new ChildClosed(CALLING, CHILD, "cancelled"),
          effectOf(ChildClosed.class, children));
    }
  }

  @Test
  void theMotherRenewsOnlyAfterTheChildCloses() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOfTheMother()) {
      StepOpened pay = childWaiting(rig);
      rig.tell(MOTHER, RenewableWorkflow.RENEW);
      awaitLine(log, WAITING);
      int whileOpen = rig.activities().loadsOf(MOTHER);
      rig.current(CHILD).decide(decision(CHILD, pay, Map.of("valor", 30.0)));
      Projection closed = rig.activities().nextProjectionOf(MOTHER);
      rig.awaitHistories(MOTHER, 2);
      rig.current(MOTHER)
          .decide(decision(MOTHER, openedAt("after", closed), Map.of()));
      RunView done = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(1, whileOpen);
      List<String> lines = log.messagesStartingWith(WAITING);
      assertEquals(1, lines.size(), lines::toString);
      assertTrue(lines.getFirst().contains(
          "run=r-1 impedimento=" + HistoryRenewal.CHILD_OPEN + " eventos="));
      assertEquals(Map.of("total", 30.0), done.data().get("sp"));
      assertEquals(1, rig.activities().children().size());
    }
  }
}
