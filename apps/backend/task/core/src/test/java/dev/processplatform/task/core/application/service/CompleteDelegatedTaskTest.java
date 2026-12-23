package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.context;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;

class CompleteDelegatedTaskTest {

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final CompleteDelegatedTask completeDelegatedTask = new CompleteDelegatedTask(
      tasks, CLOCK, EXPRESSIONS);

  @BeforeEach
  void storeAStepThatOnlyAsksToBeCompleted() {
    tasks.put(WORKSPACE, openTask(plainForm()));
  }

  private static TaskForm plainForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(), Map.of());
  }

  private HumanTask complete(TaskId task, RunId run, String eventId) {
    return await(completeDelegatedTask.execute(
        new CompleteDelegatedTask.Command(WORKSPACE, task, run, "Revisar",
            context(Actor.of(ANA), eventId))));
  }

  @Test
  void completesTheTaskInTheNameOfThePersonWhoMovedTheChild() {
    HumanTask task = complete(TASK, RUN, "evt-1");

    assertEquals(TaskState.DECIDED, task.state());
    assertEquals(Actor.of(ANA), task.decided().orElseThrow().by());
    TaskDecision decision = task.decided().orElseThrow().decision();
    assertEquals(TaskDecision.Action.COMPLETE, decision.action());
    assertEquals(Optional.of("Concluída pelo cartão filho Revisar."),
        decision.note());
    TaskDecided decided = (TaskDecided) tasks.facts().get(0);
    assertEquals("p-ana", decided.occurrence().actor());
    assertEquals("evt-1", decided.occurrence().cause());
  }

  @Test
  void changesNothingWhenTheSameRequestArrivesAgain() {
    complete(TASK, RUN, "evt-1");

    complete(TASK, RUN, "evt-1");

    assertEquals(1, tasks.writes());
  }

  @Test
  void leavesTheTaskBlockedByThePauseAsItIs() {
    tasks.put(WORKSPACE, openTask(plainForm()).block(3, bySystem("evt-p"))
        .state());

    assertEquals(TaskState.BLOCKED, complete(TASK, RUN, "evt-1").state());
    assertEquals(0, tasks.writes());
  }

  @Test
  void leavesATaskOfAnotherRunAsItIs() {
    assertEquals(TaskState.OPEN,
        complete(TASK, new RunId("r-2"), "evt-1").state());
    assertEquals(0, tasks.writes());
  }

  @Test
  void completesTheStepWhoseRequiredFieldIsHiddenWithoutAnswers() {
    FormField hidden = new FormField("f-reason", "Motivo", FieldType.TEXT,
        true, List.of(), Optional.empty(), Optional.of("motivo"),
        Optional.of("formulario.urgente"));
    FormField urgent = new FormField("f-urgent", "Urgente",
        FieldType.CHECKBOX, false, List.of(), Optional.empty(),
        Optional.of("urgente"), Optional.empty());
    tasks.put(WORKSPACE, openTask(new TaskForm(StepKind.TASK,
        Resolution.COMPLETE, List.of(), List.of(), List.of(urgent, hidden),
        Map.of())));

    assertEquals(TaskState.DECIDED, complete(TASK, RUN, "evt-1").state());
  }

  @Test
  void refusesAStepThatAsksForAChoice() {
    tasks.put(WORKSPACE, openTask(approvalForm()));

    assertFails(Code.INVALID_INPUT, completeDelegatedTask
        .execute(new CompleteDelegatedTask.Command(WORKSPACE, TASK, RUN,
            "Revisar", context(Actor.of(ANA), "evt-1"))));
  }

  @Test
  void failsForATaskThatDoesNotExist() {
    assertFails(Code.NOT_FOUND, completeDelegatedTask
        .execute(new CompleteDelegatedTask.Command(WORKSPACE,
            new TaskId("r-1.token-9"), RUN, "Revisar",
            context(Actor.of(ANA), "evt-1"))));
  }
}
