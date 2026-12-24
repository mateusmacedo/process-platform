package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.by;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.caller;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskFact.TaskInherited;
import dev.processplatform.task.core.domain.model.TaskFact.TaskPrioritized;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;

/**
 * Os atributos de instância da User Task: a prioridade, o estado no ciclo de
 * vida de Activity e o dono efetivo, ao longo de abrir, assumir e decidir.
 */
class HumanTaskAttributesTest {

  private static final TaskPriority URGENT = new TaskPriority(1);

  private static HumanTask opened() {
    return openTask(approvalForm());
  }

  private static HumanTask decided() {
    return opened().decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS)
        .state();
  }

  private static Authorship byBruno(String key) {
    return by(Actor.of(BRUNO), key);
  }

  @Test
  void anOpenedTaskIsActiveWithTheDefaultPriorityAndNoOwner() {
    HumanTask task = opened();

    assertEquals(TaskState.OPEN, task.state());
    assertEquals(ActivityState.ACTIVE, task.activityState());
    assertEquals(TaskPriority.DEFAULT, task.priority());
    assertEquals(5, task.priority().value());
    assertEquals(Optional.empty(), task.actualOwner());
  }

  @Test
  void claimingMakesThePersonTheActualOwnerAndReleasingClearsIt() {
    HumanTask claimed = opened().claim(caller(ANA), byAna("k-claim")).state();

    assertEquals(Optional.of(ANA), claimed.actualOwner());
    assertEquals(ActivityState.ACTIVE, claimed.activityState());

    HumanTask released = claimed.releaseClaim(ANA, byAna("k-release")).state();

    assertEquals(Optional.empty(), released.actualOwner());
  }

  @Test
  void decidingCompletesTheActivityAndKeepsWhoDecidedAsTheOwner() {
    HumanTask task = decided();

    assertEquals(TaskState.DECIDED, task.state());
    assertEquals(ActivityState.COMPLETED, task.activityState());
    assertEquals(Optional.of(ANA), task.actualOwner());
  }

  @Test
  void aRefusedDecisionMakesTheActivityActiveAgain() {
    HumanTask task = decided()
        .rejectDecision(RejectionReason.INVALID_DECISION, bySystem("e"))
        .state();

    assertEquals(TaskState.OPEN, task.state());
    assertEquals(ActivityState.ACTIVE, task.activityState());
    assertEquals(Optional.of(ANA), task.actualOwner());
  }

  @Test
  void thePauseKeepsTheActivityActive() {
    HumanTask task = opened().block(4, bySystem("e")).state();

    assertEquals(TaskState.BLOCKED, task.state());
    assertEquals(ActivityState.ACTIVE, task.activityState());
  }

  @Test
  void theEndedTaskTerminatesTheActivity() {
    HumanTask closed = opened().close(bySystem("e1")).state();
    HumanTask expired = opened()
        .withdraw(RUN, TOKEN_1, WithdrawalReason.EXPIRED, bySystem("e2"))
        .state();
    HumanTask superseded = opened()
        .withdraw(RUN, TOKEN_1, WithdrawalReason.INTERRUPTED, bySystem("e3"))
        .state();

    assertEquals(ActivityState.TERMINATED, closed.activityState());
    assertEquals(ActivityState.TERMINATED, expired.activityState());
    assertEquals(ActivityState.TERMINATED, superseded.activityState());
  }

  @Test
  void theActivityStatesKeepTheNamesOfTheLifecycle() {
    assertEquals("active", ActivityState.ACTIVE.value());
    assertEquals("completed", ActivityState.COMPLETED.value());
    assertEquals("terminated", ActivityState.TERMINATED.value());
  }

  @Test
  void prioritizingChangesThePriorityAndRecordsTheFact() {
    HumanTask task = opened();

    Change<HumanTask> change = task.prioritize(URGENT, byAna("k-priority"));

    assertEquals(URGENT, change.state().priority());
    assertEquals(task.candidates(), change.state().candidates());
    assertEquals(task.claim(), change.state().claim());
    assertTrue(change.state().handedOver());
    TaskPrioritized fact = (TaskPrioritized) change.facts().get(0);
    assertEquals(1, fact.priority());
    assertEquals("task.prioritized.v1", fact.type());
    assertEquals("p-ana", fact.occurrence().actor());
  }

  @Test
  void thePriorityTheTaskAlreadyHasChangesNothing() {
    Change<HumanTask> change = opened().prioritize(TaskPriority.DEFAULT,
        byAna("k-priority"));

    assertEquals(List.of(), change.facts());
  }

  @Test
  void theBlockedAndTheDecidedTaskAcceptANewPriority() {
    HumanTask blocked = opened().block(4, bySystem("e")).state();

    assertEquals(URGENT,
        blocked.prioritize(URGENT, byAna("k-1")).state().priority());
    assertEquals(URGENT,
        decided().prioritize(URGENT, byAna("k-2")).state().priority());
  }

  @Test
  void theEndedTaskRefusesANewPriorityWithTheErrorOfItsState() {
    HumanTask closed = opened().close(bySystem("e1")).state();
    HumanTask expired = opened()
        .withdraw(RUN, TOKEN_1, WithdrawalReason.EXPIRED, bySystem("e2"))
        .state();
    HumanTask superseded = opened()
        .withdraw(RUN, TOKEN_1, WithdrawalReason.PATH_ENDED, bySystem("e3"))
        .state();

    assertRefused(Code.TASK_CLOSED,
        () -> closed.prioritize(URGENT, byAna("k-1")));
    assertRefused(Code.TASK_EXPIRED,
        () -> expired.prioritize(URGENT, byAna("k-2")));
    assertRefused(Code.TASK_SUPERSEDED,
        () -> superseded.prioritize(URGENT, byAna("k-3")));
  }

  @Test
  void everyOtherChangeKeepsThePriority() {
    HumanTask urgent = opened().prioritize(URGENT, byAna("k-p")).state();

    HumanTask claimed = urgent.claim(caller(ANA), byAna("k-c")).state();
    HumanTask released = claimed.releaseClaim(ANA, byAna("k-r")).state();
    HumanTask moved = released
        .reassign(TaskCandidates.of(TaskAssignee.person(BRUNO)),
            byAna("k-a"))
        .state();
    HumanTask blocked = moved.block(4, bySystem("e1")).state();
    HumanTask resumed = blocked.release(5, bySystem("e2")).state();
    HumanTask done = resumed
        .decide(choose("x-ok"), byBruno("k-d"), EXPRESSIONS).state();
    HumanTask reopened = done
        .rejectDecision(RejectionReason.INVALID_DECISION, bySystem("e3"))
        .state();
    HumanTask superseded = reopened
        .supersededByMigration(new TaskId("r-2.token-1"), bySystem("e4"))
        .state();

    for (HumanTask task : List.of(claimed, released, moved, blocked, resumed,
        done, reopened, superseded)) {
      assertEquals(URGENT, task.priority());
    }
  }

  @Test
  void theMigratedTaskInheritsThePriority() {
    HumanTask predecessor = opened().prioritize(URGENT, byAna("k-p")).state();

    Change<HumanTask> inherited = opened().inherit(predecessor,
        bySystem("e"));

    assertEquals(URGENT, inherited.state().priority());
    assertEquals(1, inherited.facts().size());
    TaskInherited fact = (TaskInherited) inherited.facts().get(0);
    assertEquals(1, fact.priority());
  }

  @Test
  void thePriorityGivenToTheNewTaskWinsOverTheInheritance() {
    HumanTask predecessor = opened().prioritize(URGENT, byAna("k-1")).state();
    HumanTask touched = opened()
        .prioritize(new TaskPriority(9), byAna("k-2")).state();

    Change<HumanTask> inherited = touched.inherit(predecessor, bySystem("e"));

    assertEquals(9, inherited.state().priority().value());
    assertEquals(List.of(), inherited.facts());
  }

  @Test
  void theScaleGoesFromZeroToTen() {
    assertEquals(0, new TaskPriority(TaskPriority.HIGHEST).value());
    assertEquals(10, new TaskPriority(TaskPriority.LOWEST).value());
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 11})
  void refusesAPriorityOutOfTheScale(int value) {
    assertThrows(IllegalArgumentException.class,
        () -> new TaskPriority(value));
  }

  @Test
  void theTaskCompletedByTheSystemHasNoActualOwner() {
    TaskForm plain = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of());

    HumanTask task = openTask(plain)
        .completeForChild(RUN, "Filho", bySystem("e"), EXPRESSIONS).state();

    assertEquals(ActivityState.COMPLETED, task.activityState());
    assertEquals(Optional.empty(), task.actualOwner());
  }
}
