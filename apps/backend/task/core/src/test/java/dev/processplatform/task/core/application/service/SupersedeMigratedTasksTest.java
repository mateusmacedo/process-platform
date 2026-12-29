package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BOARD;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CARD;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.LAWYERS;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.PROCESS;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.caller;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.context;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static dev.processplatform.task.core.TaskSamples.openTaskFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskInherited;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;

class SupersedeMigratedTasksTest {

  private static final RunId NEW_RUN = new RunId("r-2");
  private static final TaskId NEW_TASK = TaskId.of(NEW_RUN, TOKEN_1);
  private static final long MIGRATION_VERSION = 5;

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final SupersedeMigratedTasks supersede = new SupersedeMigratedTasks(
      tasks, CLOCK);
  private final SupersedeMigratedTasks.Command migrated = new SupersedeMigratedTasks.Command(
      WORKSPACE, RUN, NEW_RUN, TOKEN_1,
      MIGRATION_VERSION, context(Actor.system(), "evt-migrated"));

  @Test
  void supersedesTheOpenTaskOfTheOldRunWithTheNewTaskAsSuccessor() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.role(BUYERS), Optional.empty()));

    await(supersede.execute(migrated));

    HumanTask old = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskState.SUPERSEDED, old.state());
    assertEquals(Optional.of(NEW_TASK), old.successor());
    assertTrue(tasks.facts().stream().anyMatch(
        fact -> fact.type().equals("task.superseded.v1")));
  }

  @Test
  void supersedesTheBlockedTaskAndMarksTheOldRunAsMigrated() {
    HumanTask blocked = openTask(TaskAssignee.anyone(), Optional.empty())
        .block(MIGRATION_VERSION - 1, bySystem("evt-pause")).state();
    tasks.put(WORKSPACE, blocked);

    await(supersede.execute(migrated));

    assertEquals(TaskState.SUPERSEDED, tasks.get(WORKSPACE, TASK).state());
    RunStatus old = tasks.runStatusOf(WORKSPACE, RUN);
    assertTrue(old.closed());
    assertEquals(Optional.of(NEW_RUN), old.migratedTo());
  }

  @Test
  void recordsTheOldRunAsThePredecessorOfTheNewRun() {
    await(supersede.execute(migrated));

    assertEquals(Optional.of(RUN),
        tasks.runStatusOf(WORKSPACE, NEW_RUN).predecessor());
  }

  @Test
  void leavesTheClosedTaskAsItIs() {
    HumanTask closed = openTask(TaskAssignee.anyone(), Optional.empty())
        .close(bySystem("evt-closed")).state();
    tasks.put(WORKSPACE, closed);

    await(supersede.execute(migrated));

    assertEquals(TaskState.CLOSED, tasks.get(WORKSPACE, TASK).state());
  }

  @Test
  void copiesTheResponsibleClaimAndDueDateToTheNewTaskWhenItAlreadyExists() {
    var due = NOW.plusSeconds(600);
    tasks.put(WORKSPACE, claimedBy(openTask(TaskAssignee.role(BUYERS),
        Optional.of(due)), ANA));
    tasks.put(WORKSPACE, openedInNewRun());

    await(supersede.execute(migrated));

    HumanTask next = tasks.get(WORKSPACE, NEW_TASK);
    assertEquals(TaskCandidates.of(TaskAssignee.role(BUYERS)),
        next.candidates());
    assertEquals(ANA, next.claim().orElseThrow().person());
    assertEquals(Optional.of(due), next.dueAt());
    assertTrue(tasks.facts().stream().anyMatch(
        fact -> fact.type().equals("task.inherited.v1")));
  }

  @Test
  void copiesEveryCandidateToTheNewTask() {
    HumanTask shared = openTaskFor(TaskAssignee.role(BUYERS),
        TaskAssignee.group(LEGAL));
    tasks.put(WORKSPACE, shared);
    tasks.put(WORKSPACE, openedInNewRun());

    await(supersede.execute(migrated));

    HumanTask next = tasks.get(WORKSPACE, NEW_TASK);
    assertEquals(shared.candidates(), next.candidates());
    TaskInherited inherited = (TaskInherited) tasks.facts().stream()
        .filter(TaskInherited.class::isInstance).findFirst().orElseThrow();
    assertEquals(List.of("GROUP#g-legal", "ROLE#role-buyers"),
        inherited.candidates());
  }

  @Test
  void doesNotOverwriteTheClaimOfThePersonWhoTookTheNewTaskBeforeTheMigration() {
    tasks.put(WORKSPACE, claimedBy(openTask(TaskAssignee.role(BUYERS),
        Optional.empty()), ANA));
    HumanTask taken = openedInNewRun().claim(caller(BRUNO),
        bySystem("evt-bruno")).state();
    tasks.put(WORKSPACE, taken);

    await(supersede.execute(migrated));
    await(supersede.execute(migrated));

    HumanTask next = tasks.get(WORKSPACE, NEW_TASK);
    assertEquals(BRUNO, next.claim().orElseThrow().person());
    assertEquals(TaskCandidates.anyone(), next.candidates());
  }

  @Test
  void doesNotOverwriteTheReassignmentOfTheNewTaskBeforeTheMigration() {
    tasks.put(WORKSPACE, claimedBy(openTask(TaskAssignee.role(BUYERS),
        Optional.empty()), ANA));
    HumanTask reassigned = openedInNewRun().reassign(
        TaskCandidates.of(TaskAssignee.role(LAWYERS)),
        bySystem("evt-reassign")).state();
    tasks.put(WORKSPACE, reassigned);

    await(supersede.execute(migrated));

    HumanTask next = tasks.get(WORKSPACE, NEW_TASK);
    assertEquals(TaskCandidates.of(TaskAssignee.role(LAWYERS)),
        next.candidates());
    assertTrue(next.claim().isEmpty());
  }

  @Test
  void supersedesTheDecidedTaskOfTheOldRunAndTheNewTaskKeepsItsResponsible() {
    var due = NOW.plusSeconds(600);
    HumanTask decided = openTask(TaskAssignee.role(BUYERS), Optional.of(due))
        .decide(choose("x-ok"), bySystem("evt-decide"), EXPRESSIONS).state();
    tasks.put(WORKSPACE, decided);

    await(supersede.execute(migrated));

    HumanTask old = tasks.get(WORKSPACE, TASK);
    assertEquals(TaskState.SUPERSEDED, old.state());
    assertEquals(Optional.of(NEW_TASK), old.successor());

    HumanTask opened = await(new OpenTask(tasks, CLOCK).execute(
        new OpenTask.Command(newRunDispatch(), context(Actor.system(),
            "evt-dispatch-new"))));
    assertEquals(TaskCandidates.of(TaskAssignee.role(BUYERS)),
        opened.candidates());
    assertEquals(Optional.of(due), opened.dueAt());
    assertEquals(TaskState.OPEN, opened.state());
  }

  @Test
  void repeatedMigrationMessageChangesNothingTheSecondTime() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(), Optional.empty()));
    await(supersede.execute(migrated));
    int facts = tasks.facts().size();

    await(supersede.execute(migrated));

    assertEquals(facts, tasks.facts().size());
    assertEquals(TaskState.SUPERSEDED, tasks.get(WORKSPACE, TASK).state());
  }

  @Test
  void aClaimOnTheOldTaskAfterTheMigrationIsRefused() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(), Optional.empty()));
    await(supersede.execute(migrated));
    HumanTask old = tasks.get(WORKSPACE, TASK);

    assertRefused(TaskError.Code.TASK_SUPERSEDED,
        () -> old.claim(caller(ANA), bySystem("evt-claim")));
  }

  @Test
  void decisionOnTheSupersededTaskSaysTheRunWasMigrated() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(), Optional.empty()));
    await(supersede.execute(migrated));
    HumanTask old = tasks.get(WORKSPACE, TASK);

    TaskDecision decision = complete(Map.of());
    Caller ana = caller(ANA);
    Authorship decided = bySystem("evt-decide");
    TaskError error = assertThrows(TaskError.class,
        () -> old.decide(decision, ana, decided, EXPRESSIONS));

    assertEquals(TaskError.Code.TASK_SUPERSEDED, error.code());
    assertTrue(error.getMessage().contains("migrada"));
  }

  @Test
  void openingTheNewTaskAfterTheMigrationCopiesTheResponsible() {
    var due = NOW.plusSeconds(600);
    tasks.put(WORKSPACE, claimedBy(openTask(TaskAssignee.role(BUYERS),
        Optional.of(due)), ANA));
    await(supersede.execute(migrated));

    HumanTask opened = await(new OpenTask(tasks, CLOCK).execute(
        new OpenTask.Command(newRunDispatch(), context(Actor.system(),
            "evt-dispatch-new"))));

    assertEquals(TaskCandidates.of(TaskAssignee.role(BUYERS)),
        opened.candidates());
    assertEquals(ANA, opened.claim().orElseThrow().person());
    assertEquals(Optional.of(due), opened.dueAt());
    assertEquals(TaskState.OPEN, opened.state());
  }

  @Test
  void openingAnOldRunTaskAfterItsMigrationStartsSuperseded() {
    RunStatus migratedRun = RunStatus.unknown(RUN)
        .migratedTo(NEW_RUN, MIGRATION_VERSION).orElseThrow();
    tasks.putRunStatus(WORKSPACE, migratedRun);

    HumanTask opened = await(new OpenTask(tasks, CLOCK).execute(
        new OpenTask.Command(dispatch(RUN), context(Actor.system(),
            "evt-late"))));

    assertEquals(TaskState.SUPERSEDED, opened.state());
    assertEquals(Optional.of(NEW_TASK), opened.successor());
    assertEquals(List.of("task.opened.v1", "task.superseded.v1"),
        tasks.facts().stream().map(TaskFact::type).toList());
  }

  private static HumanTask openedInNewRun() {
    return HumanTask.open(dispatch(NEW_RUN), bySystem("evt-new-run")).state();
  }

  private static TaskDispatch newRunDispatch() {
    return dispatch(NEW_RUN);
  }

  private static TaskDispatch dispatch(RunId run) {
    return new TaskDispatch(WORKSPACE, TaskId.of(run, TOKEN_1), run, TOKEN_1,
        CARD, BOARD, PROCESS, "n-approve", "Aprovar compra", approvalForm(),
        TaskAssignee.anyone(), Optional.empty());
  }
}
