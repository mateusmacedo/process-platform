package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.approvalForm;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneSettled;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;
import dev.processplatform.run.core.domain.model.InterpreterEffect.TimerStarted;
import dev.processplatform.run.core.domain.model.RunFact.MilestoneRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;
import dev.processplatform.run.core.domain.model.RunFact.StepDecided;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;

class ProcessRunEffectsTest {

  private static final String EVENT = "evt-step";
  private static final StepOpened APPROVAL = new StepOpened(TOKEN_1,
      "n-approve", "Aprovar compra", approvalForm(), Optional.empty(),
      Optional.empty());
  private static final MilestoneReached APPROVED_MILESTONE = new MilestoneReached(
      TOKEN_2, "n-approve", "Aprovar compra", "approved");
  private static final Outcome DONE = new Outcome(Outcome.Kind.COMPLETED,
      "Comprado");
  private static final MilestoneResult APPLIED = new MilestoneResult(
      "approved", MilestoneResult.Result.APPLIED, "col-approved",
      Optional.empty());

  @Test
  void openingAStepWaitsForAPersonAndDispatchesTheTask() {
    Change<ProcessRun> opened = activeRun().project(APPROVAL,
        bySystem(EVENT));

    assertEquals(List.of(new Activation(TOKEN_1, "n-approve",
        "Aprovar compra", Activation.Waiting.PERSON, Optional.empty())),
        opened.state().activations());
    assertEquals(List.of(new TaskDispatched(occurrence("system", EVENT),
        "r-1.token-1", "token-1", "c-1", "b-1", "p-buy", 2, "n-approve",
        "Aprovar compra", approvalForm(), Optional.empty(),
        Optional.empty())), opened.facts());
  }

  @Test
  void theTaskOfAnItemOfAForEachCarriesTheItemToTheActivation() {
    TaskForm.Item item = new TaskForm.Item(1, "Gráfica Sul");
    TaskForm form = new TaskForm(TaskForm.StepKind.FOR_EACH,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.of(item));
    StepOpened opened = new StepOpened(TOKEN_1, "n-quote", "Cotar", form,
        Optional.empty(), Optional.empty());

    Change<ProcessRun> projected = activeRun().project(opened,
        bySystem(EVENT));

    assertEquals(Optional.of(item),
        projected.state().activations().get(0).item());
    assertEquals(Optional.of(item),
        ((TaskDispatched) projected.facts().get(0)).form().item());
  }

  @Test
  void theDispatchedTaskCarriesTheAssigneeAndTheDueDateOfTheStep() {
    TaskAssignee buyers = new TaskAssignee(TaskAssignee.Kind.ROLE,
        "role-buyers");
    Instant due = NOW.plusSeconds(8 * 3600);
    StepOpened attended = new StepOpened(TOKEN_1, "n-approve",
        "Aprovar compra", approvalForm(), Optional.of(buyers),
        Optional.of(due));

    Change<ProcessRun> opened = activeRun().project(attended,
        bySystem(EVENT));

    TaskDispatched dispatched = (TaskDispatched) opened.facts().get(0);
    assertEquals(Optional.of(buyers), dispatched.assignee());
    assertEquals(Optional.of(due), dispatched.dueAt());
  }

  @Test
  void openingTheSameActivationAgainChangesNothing() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();

    assertTrue(waiting.project(APPROVAL, bySystem(EVENT)).isEmpty());
  }

  @Test
  void aDecisionOfAPersonEndsTheActivation() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();
    DecisionTaken taken = new DecisionTaken(Optional.of(TOKEN_1), "n-approve",
        "Aprovar compra", List.of("x-ok"));

    Change<ProcessRun> decided = waiting.project(taken, bySystem("evt-2"));

    assertTrue(decided.state().activations().isEmpty());
    assertEquals(List.of(new StepDecided(occurrence("system", "evt-2"),
        Optional.of("token-1"), "n-approve", "Aprovar compra",
        List.of("x-ok"))), decided.facts());
  }

  @Test
  void aDecisionOfTheRuleKeepsTheStepsInCourse() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();
    DecisionTaken taken = new DecisionTaken(Optional.empty(), "n-route",
        "Rota", List.of("x-big"));

    Change<ProcessRun> decided = waiting.project(taken, bySystem("evt-2"));

    assertEquals(waiting.activations(), decided.state().activations());
    assertEquals(List.of(new StepDecided(occurrence("system", "evt-2"),
        Optional.empty(), "n-route", "Rota", List.of("x-big"))),
        decided.facts());
  }

  @Test
  void aDecisionOfAnActivationNoLongerInCourseChangesNothing() {
    DecisionTaken taken = new DecisionTaken(Optional.of(TOKEN_1), "n-approve",
        "Aprovar compra", List.of("x-ok"));

    assertTrue(activeRun().project(taken, bySystem(EVENT)).isEmpty());
  }

  @Test
  void aMilestoneLinkedToAColumnWaitsForTheBoard() {
    Change<ProcessRun> reached = activeRun().project(APPROVED_MILESTONE,
        bySystem(EVENT));

    assertTrue(reached.state().awaitsMilestone("approved"));
    assertFalse(reached.state().awaitsMilestone("delivered"));
    assertEquals(List.of(new MilestoneRequested(occurrence("system", EVENT),
        "token-2", "c-1", "b-1", "approved")), reached.facts());
  }

  @Test
  void aMilestoneWithoutColumnOrAlreadyAwaitedDoesNotWaitAgain() {
    MilestoneReached unlinked = new MilestoneReached(TOKEN_1, "n-x", "X",
        "unlinked");
    ProcessRun waiting = activeRun().project(APPROVED_MILESTONE,
        bySystem(EVENT)).state();

    assertTrue(activeRun().project(unlinked, bySystem(EVENT)).isEmpty());
    assertTrue(
        waiting.project(APPROVED_MILESTONE, bySystem(EVENT)).isEmpty());
  }

  @Test
  void settlingTheMilestoneEndsTheWait() {
    ProcessRun waiting = activeRun().project(APPROVED_MILESTONE,
        bySystem(EVENT)).state();

    Change<ProcessRun> settled = waiting
        .project(new MilestoneSettled(TOKEN_2, APPLIED),
            bySystem("evt-applied"));

    assertFalse(settled.state().awaitsMilestone("approved"));
    assertEquals(List.of(new RunFact.MilestoneSettled(
        occurrence("system", "evt-applied"), "token-2", "approved", "applied",
        "col-approved", Optional.empty())), settled.facts());
  }

  @Test
  void aRefusedMilestoneKeepsTheReasonOfTheBoard() {
    ProcessRun waiting = activeRun().project(APPROVED_MILESTONE,
        bySystem(EVENT)).state();
    MilestoneResult refused = new MilestoneResult("approved",
        MilestoneResult.Result.REFUSED, "col-approved",
        Optional.of("column_removed"));

    Change<ProcessRun> settled = waiting.project(
        new MilestoneSettled(TOKEN_2, refused), bySystem("evt-refused"));

    assertFalse(settled.state().awaitsMilestone("approved"));
    assertEquals(List.of(new RunFact.MilestoneSettled(
        occurrence("system", "evt-refused"), "token-2", "approved", "refused",
        "col-approved", Optional.of("column_removed"))), settled.facts());
  }

  @Test
  void aStepThatLeftWithoutTheDecisionOfThePersonWithdrawsTheTask() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();

    Change<ProcessRun> withdrawn = waiting.project(
        new StepWithdrawn(TOKEN_1, "approve", "Aprovar",
            StepWithdrawn.Reason.INTERRUPTED),
        bySystem("evt-raised"));

    assertTrue(withdrawn.state().activations().isEmpty());
    assertEquals(List.of(new RunFact.TaskWithdrawn(
        occurrence("system", "evt-raised"), "r-1.token-1", "token-1",
        "interrupted")), withdrawn.facts());
  }

  @Test
  void aStepWhoseTaskExpiredWithdrawsTheTaskAsExpired() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();

    Change<ProcessRun> expired = waiting.project(
        new StepWithdrawn(TOKEN_1, "approve", "Aprovar",
            StepWithdrawn.Reason.EXPIRED),
        bySystem("r-1/expired-token-1"));

    assertTrue(expired.state().activations().isEmpty());
    assertEquals(List.of(new RunFact.TaskWithdrawn(
        occurrence("system", "r-1/expired-token-1"), "r-1.token-1",
        "token-1", "expired")), expired.facts());
  }

  @Test
  void withdrawingAStepThatDoesNotAwaitAPersonChangesNothing() {
    ProcessRun waiting = activeRun().project(APPROVED_MILESTONE,
        bySystem(EVENT)).state();
    StepWithdrawn ofMilestone = new StepWithdrawn(TOKEN_2, "s", "S",
        StepWithdrawn.Reason.PATH_ENDED);
    StepWithdrawn unknown = new StepWithdrawn(TOKEN_1, "s", "S",
        StepWithdrawn.Reason.PATH_ENDED);

    assertTrue(waiting.project(ofMilestone, bySystem(EVENT)).isEmpty());
    assertTrue(waiting.project(unknown, bySystem(EVENT)).isEmpty());
  }

  @Test
  void aTimerWaitsForTheClockWithoutATask() {
    Instant due = Instant.parse("2026-12-10T13:00:00Z");

    Change<ProcessRun> started = activeRun().project(
        new TimerStarted(TOKEN_2, "n-wait", "Esperar", due), bySystem(EVENT));

    assertEquals(List.of(new Activation(TOKEN_2, "n-wait", "Esperar",
        Activation.Waiting.TIME, Optional.empty(), Optional.empty(),
        Optional.of(due))), started.state().activations());
    assertEquals(List.of(new RunFact.TimerStarted(occurrence("system", EVENT),
        "token-2", "n-wait", "Esperar", due)), started.facts());
    assertEquals("run.timer-started.v1", started.facts().get(0).type());
  }

  @Test
  void startingTheSameTimerAgainOrAfterTheEndChangesNothing() {
    TimerStarted timer = new TimerStarted(TOKEN_2, "n-wait", "Esperar", NOW);
    ProcessRun waiting = activeRun().project(timer, bySystem(EVENT)).state();
    ProcessRun closed = activeRun().project(new Finished(DONE),
        bySystem(EVENT)).state();

    assertTrue(waiting.project(timer, bySystem("evt-again")).isEmpty());
    assertTrue(closed.project(timer, bySystem("evt-late")).isEmpty());
  }

  @Test
  void theTimerThatElapsesEndsAsTheDecisionOfItsActivation() {
    ProcessRun waiting = activeRun().project(
        new TimerStarted(TOKEN_2, "n-wait", "Esperar", NOW), bySystem(EVENT))
        .state();

    Change<ProcessRun> elapsed = waiting.project(new DecisionTaken(
        Optional.of(TOKEN_2), "n-wait", "Esperar", List.of()),
        bySystem("r-1/expired-token-2"));

    assertTrue(elapsed.state().activations().isEmpty());
    assertEquals(List.of(new StepDecided(
        occurrence("system", "r-1/expired-token-2"), Optional.of("token-2"),
        "n-wait", "Esperar", List.of())), elapsed.facts());
  }

  @Test
  void aTimerThatLeavesBeforeElapsingIsWithdrawnWithoutTellingTheTask() {
    ProcessRun waiting = activeRun().project(
        new TimerStarted(TOKEN_2, "n-wait", "Esperar", NOW), bySystem(EVENT))
        .state();

    Change<ProcessRun> withdrawn = waiting.project(
        new StepWithdrawn(TOKEN_2, "n-wait", "Esperar",
            StepWithdrawn.Reason.INTERRUPTED),
        bySystem("evt-raised"));

    assertTrue(withdrawn.state().activations().isEmpty());
    assertEquals(List.of(new RunFact.TimerWithdrawn(
        occurrence("system", "evt-raised"), "token-2", "interrupted")),
        withdrawn.facts());
    assertEquals("run.timer-withdrawn.v1", withdrawn.facts().get(0).type());
  }

  @Test
  void settlingAnActivationThatDoesNotAwaitAMilestoneChangesNothing() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();

    assertTrue(waiting.project(new MilestoneSettled(TOKEN_1, APPLIED),
        bySystem(EVENT)).isEmpty());
    assertTrue(waiting.project(new MilestoneSettled(TOKEN_2, APPLIED),
        bySystem(EVENT)).isEmpty());
  }

  @Test
  void finishingClosesWithTheOutcomeAndNoStepInCourse() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state();

    Change<ProcessRun> finished = waiting.project(new Finished(DONE),
        bySystem("evt-end"));

    ProcessRun run = finished.state();
    assertTrue(run.isClosed());
    assertTrue(run.activations().isEmpty());
    assertEquals(Optional.of(new Closing(Closing.Cause.COMPLETED,
        Optional.of(DONE), Optional.empty(), NOW)), run.closing());
    assertEquals(List.of(new RunClosed(occurrence("system", "evt-end"), "c-1",
        "b-1", "completed", Optional.of(DONE), Optional.empty())),
        finished.facts());
  }

  @Test
  void effectsAfterTheEndChangeNothing() {
    ProcessRun closed = activeRun().project(new Finished(DONE),
        bySystem(EVENT)).state();
    StepOpened another = new StepOpened(TOKEN_2, "n-pay", "Pagar",
        simpleForm(), Optional.empty(), Optional.empty());

    assertTrue(closed.project(another, bySystem("evt-late")).isEmpty());
    assertTrue(closed.project(new DecisionTaken(Optional.empty(), "n-route",
        "Rota", List.of()), bySystem("evt-late")).isEmpty());
    assertTrue(
        closed.project(APPROVED_MILESTONE, bySystem("evt-late")).isEmpty());
    assertTrue(
        closed.project(new Finished(DONE), bySystem("evt-late")).isEmpty());
  }

  @Test
  void aDecisionEndsOnlyItsOwnActivation() {
    ProcessRun waiting = activeRun().project(APPROVAL, bySystem(EVENT))
        .state().project(APPROVED_MILESTONE, bySystem(EVENT)).state();
    DecisionTaken taken = new DecisionTaken(Optional.of(TOKEN_1), "n-approve",
        "Aprovar compra", List.of("x-ok"));

    ProcessRun decided = waiting.project(taken, bySystem("evt-2")).state();

    assertEquals(List.of(TOKEN_2),
        decided.activations().stream().map(Activation::id).toList());
  }
}
