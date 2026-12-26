package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static dev.processplatform.task.core.TaskSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClosed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;

/**
 * A abertura da tarefa conforme o controle da execução já recebido: a pausa,
 * a retomada e o encerramento que chegaram antes da abertura.
 */
class HumanTaskOpeningTest {

  private static final Revision STORED = new Revision(2);

  private static Change<HumanTask> openedWith(RunStatus status) {
    return HumanTask.open(dispatch(TOKEN_1, approvalForm()), status,
        bySystem("evt-dispatch"));
  }

  private static List<String> typesOf(Change<HumanTask> change) {
    return change.facts().stream().map(TaskFact::type).toList();
  }

  @Test
  void opensClosedWhenTheRunHasAlreadyEnded() {
    Change<HumanTask> opened = openedWith(
        new RunStatus(RUN, new RunPause(true, 9), true, 12, STORED));

    assertEquals(TaskState.CLOSED, opened.state().state());
    assertEquals(List.of("task.opened.v1", "task.closed.v1"),
        typesOf(opened));
    assertEquals(new TaskClosed(occurrence("system", "evt-dispatch")),
        opened.facts().get(1));
  }

  @Test
  void opensBlockedWithTheRevisionOfThePause() {
    Change<HumanTask> opened = openedWith(
        new RunStatus(RUN, new RunPause(true, 9), false, 0, STORED));

    assertEquals(TaskState.BLOCKED, opened.state().state());
    assertEquals(new RunPause(true, 9), opened.state().runPause());
    assertEquals(new TaskBlocked(occurrence("system", "evt-dispatch"), 9),
        opened.facts().get(1));
  }

  @Test
  void opensOpenWithTheRevisionOfTheResumption() {
    Change<HumanTask> opened = openedWith(
        new RunStatus(RUN, new RunPause(false, 10), false, 0, STORED));

    assertEquals(TaskState.OPEN, opened.state().state());
    assertEquals(new RunPause(false, 10), opened.state().runPause());
    assertEquals(List.of("task.opened.v1"), typesOf(opened));
  }

  @Test
  void opensWithThePriorityOfTheDispatchAndTellsItInTheFact() {
    Change<HumanTask> opened = HumanTask.open(
        dispatch(new TaskPriority(1), ProcessData.NONE),
        bySystem("evt-dispatch"));

    assertEquals(new TaskPriority(1), opened.state().priority());
    assertEquals(new TaskOpened(occurrence("system", "evt-dispatch"), "r-1",
        "token-1", "c-1", "b-1", "p-buy", 2, "n-approve", "Aprovar compra",
        1), opened.facts().get(0));
  }
}
