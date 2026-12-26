package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.TOKEN_2;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.occurrence;
import static dev.processplatform.task.core.TaskSamples.openAdHocTask;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static dev.processplatform.task.core.TaskSamples.raise;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReopened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskSuperseded;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;

class HumanTaskEndingsTest {

  private static final String REFUSAL = "Preencha o campo Valor.";

  /** A etapa que conclui, com uma exceção que interrompe e outra que não. */
  private static TaskForm withExceptions() {
    return new TaskForm(StepKind.HUMAN_TASK, Resolution.COMPLETE, List.of(),
        List.of(new ExceptionOption("e-ask", "Pedir dados", false),
            new ExceptionOption("e-cancel", "Cancelar", true)),
        List.of(), Map.of());
  }

  private static HumanTask decided() {
    return openTask(approvalForm())
        .decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS)
        .state();
  }

  private static TaskDecided factOf(Change<HumanTask> change) {
    return (TaskDecided) change.facts().get(0);
  }

  @Test
  void raisingAnExceptionThatLeavesTheStepOpenKeepsTheTaskOpen() {
    Change<HumanTask> raised = openTask(withExceptions())
        .decide(raise("e-ask"), byAna("k-raise"), EXPRESSIONS);

    assertEquals(TaskState.OPEN, raised.state().state());
    assertEquals("e-ask", raised.state().decided().orElseThrow().decision()
        .exception().orElseThrow());
    assertEquals(Optional.of(false), factOf(raised).interrupting());
  }

  @Test
  void raisingAnInterruptingExceptionDecidesTheTask() {
    Change<HumanTask> raised = openTask(withExceptions())
        .decide(raise("e-cancel"), byAna("k-raise"), EXPRESSIONS);

    assertEquals(TaskState.DECIDED, raised.state().state());
    assertEquals(Optional.of(true), factOf(raised).interrupting());
  }

  @Test
  void completingTheStepSendsNoMarkOfException() {
    Change<HumanTask> completed = openTask(withExceptions())
        .decide(complete(Map.of()), byAna("k-complete"), EXPRESSIONS);

    assertEquals(TaskState.DECIDED, completed.state().state());
    assertEquals(Optional.empty(), factOf(completed).interrupting());
  }

  @Test
  void theTaskStaysOpenForTheDecisionAfterTheExceptionThatLeavesItOpen() {
    HumanTask raised = openTask(withExceptions())
        .decide(raise("e-ask"), byAna("k-raise"), EXPRESSIONS).state();

    Change<HumanTask> completed = raised.decide(complete(Map.of()),
        byAna("k-complete"), EXPRESSIONS);

    assertEquals(TaskState.DECIDED, completed.state().state());
  }

  @Test
  void aDecisionThatDoesNotFitTheStepReturnsTheTaskWithTheRefusal() {
    Change<HumanTask> rejected = decided().rejectDecision(
        RejectionReason.INVALID_DECISION, Optional.of(REFUSAL),
        bySystem("evt-invalid"));

    assertEquals(TaskState.OPEN, rejected.state().state());
    assertEquals(Optional.empty(), rejected.state().decided());
    assertEquals(Optional.of(REFUSAL), rejected.state().rejection());
    assertEquals(List.of(new TaskReopened(occurrence("system", "evt-invalid"),
        "open", "invalid_decision", Optional.of(REFUSAL))), rejected.facts());
  }

  @Test
  void aRefusalWithoutTextShowsAGenericOne() {
    HumanTask rejected = decided().rejectDecision(
        RejectionReason.INVALID_DECISION, Optional.of(" "),
        bySystem("evt-invalid")).state();

    assertTrue(rejected.rejection().orElseThrow()
        .startsWith("O processo recusou a decisão"));
  }

  @Test
  void aRefusedDecisionWhileTheRunIsPausedReturnsTheTaskBlocked() {
    HumanTask paused = decided().block(4, bySystem("evt-paused")).state();

    HumanTask rejected = paused.rejectDecision(
        RejectionReason.INVALID_DECISION, Optional.of(REFUSAL),
        bySystem("evt-invalid")).state();

    assertEquals(TaskState.BLOCKED, rejected.state());
    assertEquals(Optional.of(REFUSAL), rejected.rejection());
  }

  @Test
  void theNextDecisionClearsTheRefusal() {
    HumanTask rejected = decided().rejectDecision(
        RejectionReason.INVALID_DECISION, Optional.of(REFUSAL),
        bySystem("evt-invalid")).state();

    HumanTask decidedAgain = rejected.decide(choose("x-no"),
        byAna("k-again"), EXPRESSIONS).state();

    assertEquals(Optional.empty(), decidedAgain.rejection());
  }

  @Test
  void aStepClosedWithoutTheDecisionSupersedesTheOpenTask() {
    Change<HumanTask> withdrawn = openTask(approvalForm()).withdraw(RUN,
        TOKEN_1, WithdrawalReason.INTERRUPTED, bySystem("evt-withdrawn"));

    assertEquals(TaskState.SUPERSEDED, withdrawn.state().state());
    assertEquals(List.of(new TaskSuperseded(
        occurrence("system", "evt-withdrawn"), "interrupted")),
        withdrawn.facts());
  }

  @Test
  void aStepClosedWithoutTheDecisionAlsoSupersedesTheDecisionNotApplied() {
    HumanTask withdrawn = decided().withdraw(RUN, TOKEN_1,
        WithdrawalReason.PATH_ENDED, bySystem("evt-withdrawn")).state();

    assertEquals(TaskState.SUPERSEDED, withdrawn.state());
  }

  @Test
  void theConditionThatEndsTheRepetitionSupersedesTheTaskWithTheReason() {
    Change<HumanTask> withdrawn = openTask(approvalForm()).withdraw(RUN,
        TOKEN_1,
        WithdrawalReason.COMPLETION_CONDITION, bySystem("evt-withdrawn"));

    assertEquals(TaskState.SUPERSEDED, withdrawn.state().state());
    assertEquals(List.of(new TaskSuperseded(
        occurrence("system", "evt-withdrawn"), "completion_condition")),
        withdrawn.facts());
  }

  @Test
  void cancellingAnAdHocTaskSupersedesItWithTheReason() {
    Change<HumanTask> cancelled = openAdHocTask(NOW).withdraw(RUN, TOKEN_1,
        WithdrawalReason.CANCELLED, bySystem("evt-withdrawn"));

    assertEquals(TaskState.SUPERSEDED, cancelled.state().state());
    assertEquals(List.of(new TaskSuperseded(
        occurrence("system", "evt-withdrawn"), "cancelled")),
        cancelled.facts());
  }

  @Test
  void theTerminationOfTheLevelSupersedesTheOpenTask() {
    Change<HumanTask> withdrawn = openTask(approvalForm()).withdraw(RUN,
        TOKEN_1, WithdrawalReason.TERMINATED, bySystem("evt-withdrawn"));

    assertEquals(TaskState.SUPERSEDED, withdrawn.state().state());
    assertEquals(List.of(new TaskSuperseded(
        occurrence("system", "evt-withdrawn"), "terminated")),
        withdrawn.facts());
  }

  @Test
  void theWithdrawalOfAnotherActivationOrOfAFinalTaskChangesNothing() {
    HumanTask open = openTask(approvalForm());
    HumanTask closed = open.close(bySystem("evt-closed")).state();

    assertTrue(open.withdraw(RUN, TOKEN_2, WithdrawalReason.INTERRUPTED,
        bySystem("evt-withdrawn")).isEmpty());
    assertTrue(open.withdraw(new RunId("r-9"), TOKEN_1,
        WithdrawalReason.INTERRUPTED, bySystem("evt-withdrawn")).isEmpty());
    assertTrue(closed.withdraw(RUN, TOKEN_1, WithdrawalReason.INTERRUPTED,
        bySystem("evt-withdrawn")).isEmpty());
  }

  @Test
  void eachKindOfStepThatAPersonResolvesOpensATask() {
    for (StepKind kind : StepKind.values()) {
      TaskForm form = new TaskForm(kind, Resolution.COMPLETE, List.of(),
          List.of(), List.of(), Map.of());

      assertEquals(kind, openTask(form).form().kind());
    }
    assertEquals(List.of("automated-task", "send-message", "timer",
        "wait-event"),
        List.of(StepKind.AUTOMATED_TASK.value(),
            StepKind.SEND_MESSAGE.value(), StepKind.TIMER.value(),
            StepKind.WAIT_EVENT.value()));
  }

  @Test
  void anExceptionOutsideTheStepCountsAsTheEndOfTheStep() {
    assertTrue(withExceptions().endsStep(raise("e-other")));
  }
}
