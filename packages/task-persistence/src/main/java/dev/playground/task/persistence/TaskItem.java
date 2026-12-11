package dev.playground.task.persistence;

import static dev.playground.task.persistence.TaskTable.number;
import static dev.playground.task.persistence.TaskTable.text;

import dev.playground.task.core.domain.model.ActivationId;
import dev.playground.task.core.domain.model.BoardId;
import dev.playground.task.core.domain.model.CardId;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.ProcessRef;
import dev.playground.task.core.domain.model.Revision;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.RunPause;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.TaskState;
import dev.playground.task.core.domain.model.WorkspaceId;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o item da tarefa, com as chaves do {@code gsi1} e do {@code gsi2}, e o
 * item que a liga à execução; o formulário e a decisão vão em texto JSON
 * ({@link TaskParts}), a decisão fora do item quando ausente, e o texto da
 * recusa do processo ({@code rejection}) só quando há.
 */
final class TaskItem {

  static final String TASK = "taskId";
  private static final String WORKSPACE = "workspaceId";
  private static final String RUN = "runId";
  private static final String ACTIVATION = "activationId";
  private static final String CARD = "cardId";
  private static final String BOARD = "boardId";
  private static final String PROCESS = "processId";
  private static final String PROCESS_VERSION = "processVersion";
  private static final String STEP = "step";
  private static final String STEP_NAME = "stepName";
  private static final String FORM = "form";
  private static final String STATE = "state";
  private static final String RUN_PAUSED = "runPaused";
  private static final String RUN_VERSION = "runVersion";
  private static final String DECIDED = "decided";
  private static final String OPENED_AT = "openedAt";
  private static final String REJECTION = "rejection";
  private static final String REVISION = "revision";

  private TaskItem() {
  }

  /** A tarefa como fica gravada, com a revisão que a gravação cria. */
  static Map<String, AttributeValue> of(WorkspaceId workspace, HumanTask task,
      Revision stored) {
    String listed = task.state().value() + TaskTable.SEPARATOR
        + TaskTable.sortable(task.openedAt()) + TaskTable.SEPARATOR
        + task.id().value();
    Map<String, AttributeValue> item = new HashMap<>(TaskTable.keyOf(
        TaskTable.task(workspace, task.id()), TaskTable.TASK_SORT_KEY));
    item.put("gsi1pk", text(TaskTable.tasks(workspace)));
    item.put("gsi1sk", text(listed));
    item.put("gsi2pk", text(TaskTable.tasksOfBoard(workspace, task.board())));
    item.put("gsi2sk", text(listed));
    item.put(WORKSPACE, text(workspace.value()));
    item.put(TASK, text(task.id().value()));
    item.put(RUN, text(task.run().value()));
    item.put(ACTIVATION, text(task.activation().value()));
    item.put(CARD, text(task.card().value()));
    item.put(BOARD, text(task.board().value()));
    item.put(PROCESS, text(task.process().processId()));
    item.put(PROCESS_VERSION, number(task.process().version()));
    item.put(STEP, text(task.step()));
    item.put(STEP_NAME, text(task.stepName()));
    item.put(FORM, text(TaskParts.form(task.form())));
    item.put(STATE, text(task.state().value()));
    item.put(RUN_PAUSED, AttributeValue.fromBool(task.runPause().paused()));
    item.put(RUN_VERSION, number(task.runPause().runVersion()));
    task.decided().ifPresent(
        decided -> item.put(DECIDED, text(TaskParts.decided(decided))));
    task.rejection().ifPresent(message -> item.put(REJECTION, text(message)));
    item.put(OPENED_AT, text(task.openedAt().toString()));
    item.put(REVISION, number(stored.value()));
    return item;
  }

  /** O item que põe a tarefa na partição da execução, para o {@code ofRun}. */
  static Map<String, AttributeValue> inRun(WorkspaceId workspace,
      HumanTask task) {
    Map<String, AttributeValue> item = new HashMap<>(
        TaskTable.keyOf(TaskTable.tasksOfRun(workspace, task.run()),
            TaskTable.taskSortKey(task.id())));
    item.put(TASK, text(task.id().value()));
    return item;
  }

  static HumanTask toTask(Map<String, AttributeValue> item) {
    ProcessRef process = new ProcessRef(item.get(PROCESS).s(),
        Integer.parseInt(item.get(PROCESS_VERSION).n()));
    TaskState state = TaskTable.stored(TaskState.values(), TaskState::value,
        item.get(STATE).s());
    RunPause pause = new RunPause(item.get(RUN_PAUSED).bool(),
        Long.parseLong(item.get(RUN_VERSION).n()));
    return new HumanTask(new TaskId(item.get(TASK).s()),
        new WorkspaceId(item.get(WORKSPACE).s()),
        new RunId(item.get(RUN).s()),
        new ActivationId(item.get(ACTIVATION).s()),
        new CardId(item.get(CARD).s()), new BoardId(item.get(BOARD).s()),
        process, item.get(STEP).s(), item.get(STEP_NAME).s(),
        TaskParts.form(item.get(FORM).s()), state, pause,
        Optional.ofNullable(item.get(DECIDED)).map(AttributeValue::s)
            .map(TaskParts::decided),
        Instant.parse(item.get(OPENED_AT).s()),
        new Revision(Long.parseLong(item.get(REVISION).n())),
        Optional.ofNullable(item.get(REJECTION)).map(AttributeValue::s));
  }
}
