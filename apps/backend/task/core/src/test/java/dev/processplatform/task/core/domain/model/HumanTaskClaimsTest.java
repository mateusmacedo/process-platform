package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.LAWYERS;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.by;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.caller;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static dev.processplatform.task.core.TaskSamples.occurrence;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskUnclaimed;

class HumanTaskClaimsTest {

  private static final Instant LATER = NOW.plusSeconds(3600);

  private static HumanTask ofAnyone() {
    return openTask(TaskAssignee.anyone(), Optional.empty());
  }

  private static HumanTask ofBuyers() {
    return openTask(TaskAssignee.role(BUYERS), Optional.of(LATER));
  }

  private static HumanTask dueNow() {
    return openTask(TaskAssignee.anyone(), Optional.of(NOW));
  }

  private static Authorship byBruno(String key) {
    return by(Actor.of(BRUNO), key);
  }

  @Test
  void opensWithTheAssigneeAndTheDueDateOfTheDispatch() {
    HumanTask task = ofBuyers();

    assertEquals(TaskAssignee.role(BUYERS), task.assignee());
    assertEquals(Optional.of(LATER), task.dueAt());
    assertEquals(Optional.empty(), task.claim());
  }

  @Test
  void aDispatchWithoutAssigneeOpensATaskOfAnyMember() {
    HumanTask task = HumanTask.open(dispatch(TOKEN_1, approvalForm()),
        bySystem("evt")).state();

    assertEquals(TaskAssignee.anyone(), task.assignee());
    assertEquals(Optional.empty(), task.dueAt());
  }

  @Test
  void theTaskOfARoleIsOfWhoHasTheRoleNow() {
    HumanTask task = ofBuyers();

    assertTrue(task.isEligible(caller(ANA, BUYERS)));
    assertFalse(task.isEligible(caller(ANA, LAWYERS)));
    assertFalse(task.isEligible(caller(ANA)));
  }

  @Test
  void theTaskOfAPersonIsOnlyOfThatPerson() {
    HumanTask task = openTask(TaskAssignee.person(ANA), Optional.empty());

    assertTrue(task.isEligible(caller(ANA)));
    assertFalse(task.isEligible(caller(BRUNO, BUYERS)));
  }

  @Test
  void whoAssignsTheTasksSeesTheTaskTheyDoNotAnswerFor() {
    HumanTask task = ofBuyers();

    assertTrue(task.isVisibleTo(new Caller(BRUNO, Set.of(), true)));
    assertFalse(task.isVisibleTo(caller(BRUNO)));
    assertTrue(task.isVisibleTo(caller(BRUNO, BUYERS)));
  }

  @Test
  void theDueDateIsReachedAtItsInstant() {
    assertTrue(dueNow().isDue(NOW));
    assertFalse(ofBuyers().isDue(NOW));
    assertFalse(ofAnyone().isDue(NOW));
  }

  @Test
  void anEligiblePersonClaimsTheOpenTask() {
    Change<HumanTask> claimed = ofBuyers().claim(caller(ANA, BUYERS),
        byAna("k-claim"));

    assertEquals(Optional.of(new TaskClaim(ANA, NOW)),
        claimed.state().claim());
    assertEquals(List.of(new TaskClaimed(occurrence("p-ana", "k-claim"))),
        claimed.facts());
  }

  @Test
  void theTaskBlockedByThePauseCanBeClaimed() {
    HumanTask blocked = ofAnyone().block(2, bySystem("evt")).state();

    Change<HumanTask> claimed = blocked.claim(caller(ANA), byAna("k"));

    assertEquals(TaskState.BLOCKED, claimed.state().state());
    assertTrue(claimed.state().claim().isPresent());
  }

  @Test
  void claimingAgainTheTaskAlreadyClaimedByThePersonChangesNothing() {
    HumanTask mine = claimedBy(ofAnyone(), ANA);

    assertTrue(mine.claim(caller(ANA), byAna("k-again")).isEmpty());
  }

  @Test
  void aTaskClaimedByAnotherPersonRefusesTheClaim() {
    HumanTask taken = claimedBy(ofAnyone(), BRUNO);

    assertRefused(Code.TASK_ALREADY_CLAIMED,
        () -> taken.claim(caller(ANA), byAna("k")));
  }

  @Test
  void whoDoesNotAnswerForTheTaskCannotClaimIt() {
    HumanTask taken = claimedBy(ofBuyers(), BRUNO);

    assertRefused(Code.NOT_ELIGIBLE,
        () -> ofBuyers().claim(caller(ANA, LAWYERS), byAna("k")));
    assertRefused(Code.NOT_ELIGIBLE,
        () -> taken.claim(caller(ANA), byAna("k")));
  }

  @Test
  void aTaskPastItsDueDateCannotBeClaimed() {
    assertRefused(Code.TASK_EXPIRED,
        () -> dueNow().claim(caller(ANA), byAna("k")));
  }

  @Test
  void onlyAnOpenOrBlockedTaskCanBeClaimed() {
    HumanTask expired = ofAnyone().withdraw(RUN, TOKEN_1,
        WithdrawalReason.EXPIRED, bySystem("e")).state();
    HumanTask superseded = ofAnyone().withdraw(RUN, TOKEN_1,
        WithdrawalReason.INTERRUPTED, bySystem("e")).state();
    HumanTask closed = ofAnyone().close(bySystem("e")).state();
    HumanTask decided = ofAnyone()
        .decide(choose("x-ok"), byBruno("k"), EXPRESSIONS)
        .state();

    assertRefused(Code.TASK_EXPIRED,
        () -> expired.claim(caller(ANA), byAna("k")));
    assertRefused(Code.TASK_SUPERSEDED,
        () -> superseded.claim(caller(ANA), byAna("k")));
    assertRefused(Code.TASK_CLOSED,
        () -> closed.claim(caller(ANA), byAna("k")));
    assertRefused(Code.TASK_CLOSED,
        () -> decided.claim(caller(ANA), byAna("k")));
  }

  @Test
  void whoClaimedTheTaskGivesItBack() {
    Change<HumanTask> released = claimedBy(ofAnyone(), ANA)
        .releaseClaim(ANA, byAna("k-release"));

    assertEquals(Optional.empty(), released.state().claim());
    assertEquals(
        List.of(new TaskUnclaimed(occurrence("p-ana", "k-release"))),
        released.facts());
  }

  @Test
  void givingBackATaskNobodyClaimedChangesNothing() {
    assertTrue(ofAnyone().releaseClaim(ANA, byAna("k")).isEmpty());
  }

  @Test
  void onlyWhoClaimedTheTaskGivesItBack() {
    HumanTask taken = claimedBy(ofAnyone(), BRUNO);

    assertRefused(Code.NOT_ASSIGNEE, () -> taken.releaseClaim(ANA,
        byAna("k")));
  }

  @Test
  void aDecidedTaskIsNotGivenBack() {
    HumanTask decided = ofAnyone()
        .decide(choose("x-ok"), byAna("k"), EXPRESSIONS)
        .state();

    assertRefused(Code.TASK_CLOSED, () -> decided.releaseClaim(ANA,
        byAna("k-release")));
  }

  @Test
  void reassigningChangesTheAssigneeAndFreesTheTask() {
    Change<HumanTask> reassigned = claimedBy(ofBuyers(), ANA)
        .reassign(TaskAssignee.person(BRUNO), byAna("k-assign"));

    assertEquals(TaskAssignee.person(BRUNO), reassigned.state().assignee());
    assertEquals(Optional.empty(), reassigned.state().claim());
    assertEquals(List.of(new TaskAssigned(occurrence("p-ana", "k-assign"),
        "PERSON#p-bruno")), reassigned.facts());
  }

  @Test
  void reassigningToTheSameAssigneeFreesTheClaimedTaskOnly() {
    HumanTask free = ofBuyers();
    HumanTask taken = claimedBy(free, ANA);

    assertTrue(free.reassign(TaskAssignee.role(BUYERS), byAna("k"))
        .isEmpty());
    assertEquals(Optional.empty(), taken
        .reassign(TaskAssignee.role(BUYERS), byAna("k")).state().claim());
  }

  @Test
  void aDecidedTaskCanStillBeReassigned() {
    HumanTask decided = ofAnyone()
        .decide(choose("x-ok"), byAna("k"), EXPRESSIONS)
        .state();

    assertEquals(TaskAssignee.role(LAWYERS), decided
        .reassign(TaskAssignee.role(LAWYERS), byAna("k-2")).state()
        .assignee());
  }

  @Test
  void aFinalTaskRefusesTheReassignmentWithTheErrorOfItsState() {
    TaskAssignee bruno = TaskAssignee.person(BRUNO);
    HumanTask expired = ofAnyone().withdraw(RUN, TOKEN_1,
        WithdrawalReason.EXPIRED, bySystem("e")).state();
    HumanTask superseded = ofAnyone().withdraw(RUN, TOKEN_1,
        WithdrawalReason.PATH_ENDED, bySystem("e")).state();
    HumanTask closed = ofAnyone().close(bySystem("e")).state();

    assertRefused(Code.TASK_EXPIRED,
        () -> expired.reassign(bruno, byAna("k")));
    assertRefused(Code.TASK_SUPERSEDED,
        () -> superseded.reassign(bruno, byAna("k")));
    assertRefused(Code.TASK_CLOSED,
        () -> closed.reassign(bruno, byAna("k")));
  }
}
