package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.Finished;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowUpdateHandle;
import io.temporal.client.WorkflowUpdateStage;

/**
 * A tarefa que se repete e a avulsa no recomeço do histórico (ADR 0029): a
 * execução que recomeça no meio delas segue como a que nunca recomeçou.
 */
class InterpreterWorkflowRenewalTasksTest {

  private static final String RUN = "r-1";
  private static final String CALL = "Ligar para o cliente";
  private static final String FIRST = "ad-hoc-1";
  private static final String SECOND = "ad-hoc-2";
  private static final String REPEATED = "Pedido repetido depois do recomeço";
  private static final List<AssigneeView> SALES = List
      .of(new AssigneeView("group", "g-vendas"));

  private static Node attended(Repetition repetition) {
    return repeated(node("h", NodeKind.HUMAN_TASK), repetition);
  }

  /** Responde a mais antiga até o Fim, com ou sem o recomeço a cada passo. */
  private static List<Projection> answerAll(Node attended,
      boolean renewing) {
    try (WorkflowRig rig = WorkflowRig
        .renewable(sequence(attended, task("after")))) {
      rig.start(RUN, List.of());
      List<Projection> projected = new ArrayList<>();
      List<StepOpened> open = new ArrayList<>();
      Projection last = rig.activities().nextProjection();
      projected.add(last);
      while (effectsOf(Finished.class, last).isEmpty()) {
        track(open, last);
        if (renewing) {
          rig.renew(RUN);
        }
        rig.current(RUN).decide(complete(open.removeFirst()));
        last = rig.activities().nextProjection();
        projected.add(last);
      }
      return projected;
    }
  }

  private static void track(List<StepOpened> open, Projection last) {
    List<String> gone = effectsOf(StepWithdrawn.class, last).stream()
        .map(StepWithdrawn::activation).toList();
    open.removeIf(step -> gone.contains(step.activation()));
    open.addAll(effectsOf(StepOpened.class, last));
  }

  private static void assertRenewingChangesNothing(Node attended) {
    assertEquals(answerAll(attended, false), answerAll(attended, true));
  }

  @Test
  void theNextInstanceKeepsItsItemAfterTheRenewal() {
    assertRenewingChangesNothing(
        attended(perItem(SEQUENTIAL, "['Norte', 'Sul']")));
  }

  @Test
  void theNextInstanceKeepsItsNumberAfterTheRenewal() {
    assertRenewingChangesNothing(attended(times(SEQUENTIAL, "3")));
  }

  @Test
  void theNextInstanceKeepsItsCandidateAfterTheRenewal() {
    assertRenewingChangesNothing(attended(perCandidate(SEQUENTIAL))
        .with(NodeField.CANDIDATES, List.of(new Candidate("person", "p-ana"),
            new Candidate("person", "p-bia"))));
  }

  @Test
  void theCompletionConditionCountsTheAnswersFromBeforeTheRenewal() {
    assertRenewingChangesNothing(attended(
        until(times(PARALLEL, "4"), "repeticao.concluidas >= 2")));
  }

  private static AdHocOpening opening(String request) {
    return new AdHocOpening(request, "evt-" + request, CALL, null, null,
        SALES);
  }

  private static DecisionInput answer(String activation) {
    return new DecisionInput("e-" + activation, RUN + "." + activation,
        activation, activation, DecisionInput.COMPLETE, List.of(),
        Map.of("answer", "Falei com a cliente."), null, null);
  }

  @Test
  void theAdHocActivityStillHoldsTheEndAfterTheRenewal() {
    try (WorkflowRig rig = WorkflowRig.renewable(sequence(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened step = openedAt("t", rig.activities().nextProjection());
      workflow.openAdHocActivity(opening("k-1"));
      rig.activities().nextProjection();
      rig.renew(RUN);
      rig.current(RUN).openAdHocActivity(opening("k-2"));
      StepOpened second = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      rig.current(RUN).cancelAdHocActivity(
          new AdHocCancellation("k-3", "evt-k-3", SECOND));
      rig.activities().nextProjection();
      rig.current(RUN).decide(complete(step));
      rig.activities().nextProjection();
      List<String> waiting = rig.current(RUN).view().openSteps();
      rig.current(RUN).decide(answer(FIRST));
      Projection answered = rig.activities().nextProjection();

      assertEquals(SECOND, second.activation());
      assertEquals(List.of(FIRST), waiting);
      assertEquals(1, effectsOf(Finished.class, answered).size());
    }
  }

  @Test
  void theRepeatedAdHocRequestsOpenAndCancelNothingAfterTheRenewal() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(sequence(task("t")))) {
      AdHocCancellation cancelled = new AdHocCancellation("k-2", "evt-k-2",
          FIRST);
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.openAdHocActivity(opening("k-1"));
      rig.activities().nextProjection();
      workflow.cancelAdHocActivity(cancelled);
      rig.activities().nextProjection();
      rig.renew(RUN);
      asUpdate(rig, RunWorkflow.OPEN_AD_HOC_UPDATE, "k-1", opening("k-1"))
          .getResult();
      asUpdate(rig, RunWorkflow.CANCEL_AD_HOC_UPDATE, "k-2", cancelled)
          .getResult();

      assertEquals(1, rig.current(RUN).view().openSteps().size());
      assertEquals(2, log.messagesStartingWith(REPEATED).size());
    }
  }

  /** NOTE: o pedido que chega antes de o plano ser carregado espera o estado. */
  @Test
  void theAdHocRequestThatArrivesBeforeTheStateWaitsForIt() {
    try (WorkflowRig rig = WorkflowRig.renewable(sequence(task("t")))) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.activities().holdLoads();
      rig.renew(RUN);
      WorkflowUpdateHandle<Void> asked = asUpdate(rig,
          RunWorkflow.OPEN_AD_HOC_UPDATE, "k-1", opening("k-1"));
      rig.activities().releaseLoads();
      asked.getResult();
      StepOpened opened = effectOf(StepOpened.class,
          rig.activities().nextProjection());

      assertEquals(FIRST, opened.activation());
    }
  }

  private static WorkflowUpdateHandle<Void> asUpdate(WorkflowRig rig,
      String name, String id, Object asked) {
    return rig.stub(RUN).startUpdate(
        UpdateOptions.newBuilder(Void.class).setUpdateName(name)
            .setUpdateId(id).setWaitForStage(WorkflowUpdateStage.ACCEPTED)
            .build(),
        asked);
  }
}
