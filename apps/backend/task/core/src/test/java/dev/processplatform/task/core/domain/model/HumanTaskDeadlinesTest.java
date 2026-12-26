package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.caller;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.occurrence;
import static dev.processplatform.task.core.TaskSamples.openAdHocTask;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskFact.TaskExpired;

/** A decisão de quem responde pela tarefa, o prazo e o vencimento. */
class HumanTaskDeadlinesTest {

  private static final Instant EARLIER = NOW.minusSeconds(60);

  private static HumanTask ofBuyers() {
    return openTask(TaskAssignee.role(BUYERS), Optional.empty());
  }

  private static HumanTask ofAnyone(Optional<Instant> dueAt) {
    return openTask(TaskAssignee.anyone(), dueAt);
  }

  private static HumanTask expired(HumanTask task) {
    return task.withdraw(RUN, TOKEN_1, WithdrawalReason.EXPIRED,
        bySystem("evt-expired")).state();
  }

  @Test
  void decidingAFreeTaskClaimsItForWhoDecides() {
    HumanTask decided = ofBuyers()
        .decide(choose("x-ok"), caller(ANA, BUYERS), byAna("k"), EXPRESSIONS)
        .state();

    assertEquals(TaskState.DECIDED, decided.state());
    assertEquals(Optional.of(new TaskClaim(ANA, NOW)), decided.claim());
  }

  @Test
  void decidingATaskAlreadyClaimedKeepsWhenItWasClaimed() {
    Authorship aMinuteLater = new Authorship(WORKSPACE, Actor.of(ANA),
        new IdempotencyKey("k"), NOW.plusSeconds(60));

    HumanTask decided = claimedBy(ofBuyers(), ANA)
        .decide(choose("x-ok"), caller(ANA, BUYERS), aMinuteLater, EXPRESSIONS)
        .state();

    assertEquals(Optional.of(new TaskClaim(ANA, NOW)), decided.claim());
  }

  @Test
  void theSystemDecidingLeavesTheClaimAsItIs() {
    HumanTask decided = ofAnyone(Optional.empty())
        .decide(choose("x-ok"), bySystem("evt"), EXPRESSIONS).state();

    assertEquals(Optional.empty(), decided.claim());
  }

  @Test
  void whoDoesNotAnswerForTheTaskCannotDecideIt() {
    assertRefused(Code.NOT_ASSIGNEE, () -> ofBuyers().decide(choose("x-ok"),
        caller(ANA), byAna("k"), EXPRESSIONS));
  }

  @Test
  void aTaskClaimedByAnotherPersonCannotBeDecided() {
    HumanTask taken = claimedBy(ofBuyers(), BRUNO);

    assertRefused(Code.NOT_ASSIGNEE, () -> taken.decide(choose("x-ok"),
        caller(ANA, BUYERS), byAna("k"), EXPRESSIONS));
  }

  @Test
  void aDecisionAfterTheDueDateIsRefusedAsExpired() {
    HumanTask late = ofAnyone(Optional.of(EARLIER));

    assertRefused(Code.TASK_EXPIRED,
        () -> late.decide(choose("x-ok"), caller(ANA), byAna("k"),
            EXPRESSIONS));
    assertRefused(Code.TASK_EXPIRED,
        () -> late.decide(choose("x-ok"), byAna("k"), EXPRESSIONS));
  }

  @Test
  void theDueDateOfAnAdHocTaskOnlyInforms() {
    HumanTask late = openAdHocTask(EARLIER);
    TaskDecision answer = new TaskDecision(TaskDecision.Action.COMPLETE,
        List.of(), Map.of("answer", "Segue o comprovante"), Optional.empty(),
        Optional.empty());

    HumanTask decided = late
        .decide(answer, caller(ANA), byAna("k"), EXPRESSIONS).state();

    assertFalse(late.isDue(NOW));
    assertEquals(Optional.of(EARLIER), late.dueAt());
    assertEquals(TaskState.DECIDED, decided.state());
  }

  @Test
  void theDueDateWeighsMoreThanWhoAnswersAndThanThePause() {
    HumanTask lateOfBuyers = openTask(TaskAssignee.role(BUYERS),
        Optional.of(EARLIER));
    HumanTask blockedOfBuyers = ofBuyers().block(3, bySystem("e")).state();

    assertRefused(Code.TASK_EXPIRED, () -> lateOfBuyers
        .decide(choose("x-ok"), caller(ANA), byAna("k"), EXPRESSIONS));
    assertRefused(Code.NOT_ASSIGNEE, () -> blockedOfBuyers
        .decide(choose("x-ok"), caller(ANA), byAna("k"), EXPRESSIONS));
    assertRefused(Code.RUN_PAUSED, () -> blockedOfBuyers
        .decide(choose("x-ok"), caller(ANA, BUYERS), byAna("k"), EXPRESSIONS));
  }

  @Test
  void aLateDecisionOnAnExpiredOrSupersededTaskSaysSo() {
    HumanTask superseded = ofAnyone(Optional.empty()).withdraw(RUN, TOKEN_1,
        WithdrawalReason.INTERRUPTED, bySystem("e")).state();
    HumanTask gone = expired(ofAnyone(Optional.empty()));

    assertRefused(Code.TASK_EXPIRED,
        () -> gone.decide(choose("x-ok"), caller(ANA), byAna("k"),
            EXPRESSIONS));
    assertRefused(Code.TASK_SUPERSEDED,
        () -> superseded.decide(choose("x-ok"), caller(ANA), byAna("k"),
            EXPRESSIONS));
  }

  @Test
  void theDueDateWithdrawalLeavesTheTaskExpired() {
    Change<HumanTask> withdrawn = ofAnyone(Optional.of(EARLIER)).withdraw(
        RUN, TOKEN_1, WithdrawalReason.EXPIRED, bySystem("evt-expired"));

    assertEquals(TaskState.EXPIRED, withdrawn.state().state());
    assertEquals(
        List.of(new TaskExpired(occurrence("system", "evt-expired"))),
        withdrawn.facts());
  }

  @Test
  void theDecisionNotAppliedAlsoExpiresWithTheDueDate() {
    HumanTask decided = ofAnyone(Optional.empty())
        .decide(choose("x-ok"), byAna("k"), EXPRESSIONS).state();

    assertEquals(TaskState.EXPIRED, expired(decided).state());
  }

  @Test
  void aRejectionThatArrivesAfterTheExpiryChangesNothing() {
    HumanTask decided = ofAnyone(Optional.empty())
        .decide(choose("x-ok"), byAna("k"), EXPRESSIONS).state();
    HumanTask gone = expired(decided);

    assertTrue(gone.rejectDecision(RejectionReason.RUN_PAUSED,
        bySystem("evt-rejected")).isEmpty());
    assertTrue(gone.close(bySystem("evt-closed")).isEmpty());
    assertTrue(gone.block(9, bySystem("evt-paused")).isEmpty());
    assertTrue(gone.withdraw(RUN, TOKEN_1, WithdrawalReason.EXPIRED,
        bySystem("evt-again")).isEmpty());
  }

  @Test
  void theChildCardDoesNotCompleteATaskPastItsDueDate() {
    HumanTask late = ofAnyone(Optional.of(EARLIER));

    assertTrue(late.completeForChild(RUN, "Revisar", byAna("evt"), EXPRESSIONS)
        .isEmpty());
  }

  @Test
  void aDecisionWithoutTheCheckOfWhoAnswersStillClaimsForThePerson() {
    HumanTask decided = ofAnyone(Optional.empty())
        .decide(choose("x-ok"), byAna("evt"), EXPRESSIONS).state();

    assertEquals(ANA, decided.claim().orElseThrow().person());
  }
}
