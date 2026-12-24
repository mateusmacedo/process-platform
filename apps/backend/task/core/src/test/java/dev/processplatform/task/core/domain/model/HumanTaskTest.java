package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BOARD;
import static dev.processplatform.task.core.TaskSamples.CARD;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.PROCESS;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static dev.processplatform.task.core.TaskSamples.occurrence;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static dev.processplatform.task.core.TaskSamples.supplierForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClosed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReleased;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReopened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskSuperseded;

class HumanTaskTest {

  private static HumanTask decided() {
    return openTask(approvalForm())
        .decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS)
        .state();
  }

  private static HumanTask blocked() {
    return openTask(approvalForm()).block(4, bySystem("evt-paused")).state();
  }

  @Test
  void opensForTheDecisionWithTheDispatchedStep() {
    Change<HumanTask> opened = HumanTask
        .open(dispatch(TOKEN_1, approvalForm()), bySystem("evt-dispatch"));

    HumanTask task = opened.state();
    assertEquals(TASK, task.id());
    assertEquals(WORKSPACE, task.workspace());
    assertEquals(RUN, task.run());
    assertEquals(TOKEN_1, task.activation());
    assertEquals(CARD, task.card());
    assertEquals(BOARD, task.board());
    assertEquals(PROCESS, task.process());
    assertEquals(TaskState.OPEN, task.state());
    assertEquals(RunPause.unknown(), task.runPause());
    assertEquals(NOW, task.openedAt());
    assertEquals(Revision.unsaved(), task.revision());
    assertEquals(List.of(new TaskOpened(occurrence("system", "evt-dispatch"),
        "r-1", "token-1", "c-1", "b-1", "p-buy", 2, "n-approve",
        "Aprovar compra")), opened.facts());
  }

  @Test
  void theDispatchedTaskIsTheTaskOfTheActivation() {
    TaskId anotherActivationTask = new TaskId("r-1.token-9");
    TaskForm form = approvalForm();

    assertThrows(IllegalArgumentException.class,
        () -> new TaskDispatch(WORKSPACE, anotherActivationTask, RUN, TOKEN_1,
            CARD, BOARD, PROCESS, "n-1", "Etapa", form));
  }

  @Test
  void theValueOfAHiddenFieldStaysOutOfTheRecordAndOfTheEvent() {
    Map<String, Object> shown = Map.of("f-type", "PF", "f-name", "Ana");

    Change<HumanTask> decision = openTask(supplierForm()).decide(
        complete(Map.of("f-type", "PF", "f-name", "Ana", "f-cnpj",
            "11.111.111/0001-11")),
        byAna("k-decide"), EXPRESSIONS);

    assertEquals(shown,
        decision.state().decided().orElseThrow().decision().values());
    TaskDecided fact = (TaskDecided) decision.facts().get(0);
    assertEquals(shown, fact.values());
  }

  @Test
  void raisingAnExceptionAlsoLeavesTheHiddenValuesOut() {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(),
        List.of(new TaskForm.ExceptionOption("e-ask", "Dúvida", false)),
        supplierForm().fields(), Map.of());
    TaskDecision raised = new TaskDecision(TaskDecision.Action.RAISE,
        List.of(), Map.of("f-type", "PF", "f-cnpj", "1"), Optional.empty(),
        Optional.of("e-ask"));

    Change<HumanTask> decision = openTask(form).decide(raised,
        byAna("k-raise"), EXPRESSIONS);

    TaskDecided fact = (TaskDecided) decision.facts().get(0);
    assertEquals(Map.of("f-type", "PF"), fact.values());
  }

  @Test
  void decidingAnOpenTaskRecordsWhoDecidedAndSendsTheDecision() {
    Change<HumanTask> decision = openTask(approvalForm())
        .decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS);

    HumanTask task = decision.state();
    assertEquals(TaskState.DECIDED, task.state());
    assertEquals(Optional.of(new Decided(choose("x-ok"), Actor.of(ANA), NOW)),
        task.decided());
    assertEquals(List.of(new TaskDecided(occurrence("p-ana", "k-decide"),
        "r-1", "token-1", "n-approve", "choose", List.of("x-ok"),
        Map.of("f-note", "ok"), Optional.of("Pode comprar"),
        Optional.empty())), decision.facts());
  }

  @Test
  void aBlockedTaskRefusesTheDecisionWithRunPaused() {
    assertRefused(Code.RUN_PAUSED,
        () -> blocked().decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS));
  }

  @Test
  void aTaskThatIsNotOpenRefusesTheDecisionWithTheErrorOfItsState() {
    HumanTask superseded = decided()
        .rejectDecision(RejectionReason.RUN_CLOSED, bySystem("e")).state();
    HumanTask closed = openTask(approvalForm()).close(bySystem("e")).state();

    assertRefused(Code.TASK_CLOSED,
        () -> decided().decide(choose("x-no"), byAna("k-2"), EXPRESSIONS));
    assertRefused(Code.TASK_SUPERSEDED,
        () -> superseded.decide(choose("x-no"), byAna("k-2"), EXPRESSIONS));
    assertRefused(Code.TASK_CLOSED,
        () -> closed.decide(choose("x-no"), byAna("k-2"), EXPRESSIONS));
  }

  @Test
  void aDecisionTheStepDoesNotAcceptIsRefused() {
    assertRefused(Code.INVALID_INPUT,
        () -> openTask(approvalForm()).decide(choose("x-maybe"),
            byAna("k-decide"), EXPRESSIONS));
  }

  @Test
  void aDecidedTaskKeepsItsDecision() {
    TaskForm form = approvalForm();
    RunPause unknownPause = RunPause.unknown();
    Optional<Decided> noDecision = Optional.empty();
    Revision unsaved = Revision.unsaved();

    assertThrows(IllegalArgumentException.class,
        () -> new HumanTask(TASK, WORKSPACE, RUN, TOKEN_1, CARD, BOARD,
            PROCESS, "n-approve", "Aprovar compra", form, TaskState.DECIDED,
            unknownPause, noDecision, NOW, unsaved));
  }

  @Test
  void aTaskBuiltWithoutTheAssignmentIsOfAnyMemberFreeAndWithoutDueDate() {
    HumanTask open = openTask(approvalForm());

    HumanTask withRefusal = new HumanTask(TASK, WORKSPACE, RUN, TOKEN_1,
        CARD, BOARD, PROCESS, "n-approve", "Aprovar compra", open.form(),
        TaskState.OPEN, RunPause.unknown(), Optional.empty(), NOW,
        Revision.unsaved(), Optional.of("Recusada"));
    HumanTask plain = new HumanTask(TASK, WORKSPACE, RUN, TOKEN_1, CARD,
        BOARD, PROCESS, "n-approve", "Aprovar compra", open.form(),
        TaskState.OPEN, RunPause.unknown(), Optional.empty(), NOW,
        Revision.unsaved());

    for (HumanTask task : List.of(withRefusal, plain)) {
      assertEquals(TaskCandidates.anyone(), task.candidates());
      assertEquals(Optional.empty(), task.claim());
      assertEquals(Optional.empty(), task.dueAt());
    }
    assertEquals(Optional.empty(), plain.rejection());
  }

  @Test
  void thePauseBlocksAndTheResumptionReleasesTheOpenTask() {
    Change<HumanTask> block = openTask(approvalForm()).block(4,
        bySystem("evt-paused"));
    Change<HumanTask> release = block.state().release(5,
        bySystem("evt-resumed"));

    assertEquals(TaskState.BLOCKED, block.state().state());
    assertEquals(new RunPause(true, 4), block.state().runPause());
    assertEquals(List.of(new TaskBlocked(occurrence("system", "evt-paused"),
        4)), block.facts());
    assertEquals(TaskState.OPEN, release.state().state());
    assertEquals(List.of(new TaskReleased(
        occurrence("system", "evt-resumed"), 5)), release.facts());
  }

  @Test
  void aPauseOrResumptionNotNewerThanTheLastOneChangesNothing() {
    HumanTask task = blocked();

    assertTrue(task.block(4, bySystem("again")).isEmpty());
    assertTrue(task.release(3, bySystem("late")).isEmpty());
  }

  @Test
  void aResumptionOfAnOpenTaskOnlyRemembersTheVersion() {
    Change<HumanTask> release = openTask(approvalForm()).release(6,
        bySystem("evt-resumed"));

    assertEquals(TaskState.OPEN, release.state().state());
    assertEquals(new RunPause(false, 6), release.state().runPause());
  }

  @Test
  void aDecidedTaskRemembersThePauseAndGoesBackBlockedWhenRejectedByIt() {
    HumanTask paused = decided().block(4, bySystem("evt-paused")).state();

    Change<HumanTask> rejected = paused
        .rejectDecision(RejectionReason.RUN_PAUSED, bySystem("evt-rejected"));

    assertEquals(TaskState.DECIDED, paused.state());
    assertEquals(TaskState.BLOCKED, rejected.state().state());
    assertEquals(Optional.empty(), rejected.state().decided());
    assertEquals(List.of(new TaskReopened(
        occurrence("system", "evt-rejected"), "blocked", "run_paused",
        Optional.empty())), rejected.facts());
  }

  @Test
  void aDecisionRejectedByAPauseAlreadyOverReopensTheTask() {
    Change<HumanTask> rejected = decided()
        .rejectDecision(RejectionReason.RUN_PAUSED, bySystem("evt-rejected"));

    assertEquals(TaskState.OPEN, rejected.state().state());
    assertEquals(List.of(new TaskReopened(
        occurrence("system", "evt-rejected"), "open", "run_paused",
        Optional.empty())), rejected.facts());
  }

  @Test
  void aDecisionRejectedByTheEndOrByAResolvedStepIsSuperseded() {
    Change<HumanTask> closedRun = decided()
        .rejectDecision(RejectionReason.RUN_CLOSED, bySystem("evt-1"));
    Change<HumanTask> resolved = decided().rejectDecision(
        RejectionReason.STEP_ALREADY_RESOLVED, bySystem("evt-2"));

    assertEquals(TaskState.SUPERSEDED, closedRun.state().state());
    assertEquals(List.of(new TaskSuperseded(occurrence("system", "evt-1"),
        "run_closed")), closedRun.facts());
    assertEquals(TaskState.SUPERSEDED, resolved.state().state());
  }

  @Test
  void aRejectionOfATaskThatIsNotDecidedChangesNothing() {
    assertTrue(openTask(approvalForm())
        .rejectDecision(RejectionReason.RUN_CLOSED, bySystem("e")).isEmpty());
  }

  @Test
  void theEndOfTheRunClosesTheTasksThatAreNotFinal() {
    Change<HumanTask> open = openTask(approvalForm()).close(bySystem("evt"));
    Change<HumanTask> decidedOne = decided().close(bySystem("evt"));

    assertEquals(TaskState.CLOSED, open.state().state());
    assertEquals(List.of(new TaskClosed(occurrence("system", "evt"))),
        open.facts());
    assertEquals(TaskState.CLOSED, decidedOne.state().state());
    assertTrue(open.state().close(bySystem("again")).isEmpty());
  }

  @Test
  void aFinalTaskIgnoresThePauseAndTheResumption() {
    HumanTask superseded = decided()
        .rejectDecision(RejectionReason.RUN_CLOSED, bySystem("e")).state();

    assertTrue(superseded.block(9, bySystem("e")).isEmpty());
    assertTrue(superseded.release(9, bySystem("e")).isEmpty());
    assertTrue(superseded.close(bySystem("e")).isEmpty());
  }
}
