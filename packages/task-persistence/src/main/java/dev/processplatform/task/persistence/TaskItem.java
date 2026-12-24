package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskTable.number;
import static dev.processplatform.task.persistence.TaskTable.text;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.CardId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessRef;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunPause;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskClaim;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPriority;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o item da tarefa, com as chaves do {@code gsi1}, do {@code gsi2} e do
 * {@code gsi4}, e o item que a liga à execução; o formulário e a decisão vão
 * em texto JSON ({@link TaskParts}), a decisão fora do item quando ausente, e
 * o texto da recusa do processo ({@code rejection}), quem assumiu
 * ({@code claimedBy} e {@code claimedAt}) e o prazo ({@code dueAt}) só quando
 * há. O item gravado antes do responsável lê como a tarefa sem responsável,
 * sem quem a assumiu e sem prazo, e o gravado antes da prioridade, como o de
 * prioridade padrão.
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
  private static final String ASSIGNEE = "assigneeKey";
  private static final String CLAIMED_BY = "claimedBy";
  private static final String CLAIMED_AT = "claimedAt";
  private static final String DUE_AT = "dueAt";
  private static final String SUCCESSOR = "successorId";
  private static final String HANDED_OVER = "handedOver";
  private static final String PRIORITY = "priority";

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
    item.put("gsi4pk",
        text(TaskTable.tasksOfAssignee(workspace, task.assignee())));
    item.put("gsi4sk", text(listed));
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
    item.put(ASSIGNEE, text(task.assignee().key()));
    task.claim().ifPresent(claim -> {
      item.put(CLAIMED_BY, text(claim.person().value()));
      item.put(CLAIMED_AT, text(claim.at().toString()));
    });
    task.dueAt().ifPresent(due -> item.put(DUE_AT, text(due.toString())));
    task.successor().ifPresent(
        successor -> item.put(SUCCESSOR, text(successor.value())));
    item.put(HANDED_OVER, AttributeValue.fromBool(task.handedOver()));
    item.put(PRIORITY, number(task.priority().value()));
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
        Optional.ofNullable(item.get(REJECTION)).map(AttributeValue::s),
        assigneeOf(item), claimOf(item), dueOf(item), successorOf(item),
        handedOverOf(item), priorityOf(item));
  }

  /** O item gravado antes deste campo lê com a prioridade padrão. */
  private static TaskPriority priorityOf(Map<String, AttributeValue> item) {
    AttributeValue stored = item.get(PRIORITY);
    if (stored == null) {
      return TaskPriority.DEFAULT;
    }
    return new TaskPriority(Integer.parseInt(stored.n()));
  }

  /**
   * WHY: item gravado antes deste campo é tratado como já tocado, para a
   * migração nunca trocar o responsável de quem talvez já agiu nele.
   */
  private static boolean handedOverOf(Map<String, AttributeValue> item) {
    AttributeValue stored = item.get(HANDED_OVER);
    return stored == null || stored.bool();
  }

  /** Vazio em item gravado antes da migração de versão. */
  private static Optional<TaskId> successorOf(
      Map<String, AttributeValue> item) {
    return Optional.ofNullable(item.get(SUCCESSOR)).map(AttributeValue::s)
        .map(TaskId::new);
  }

  private static TaskAssignee assigneeOf(Map<String, AttributeValue> item) {
    AttributeValue stored = item.get(ASSIGNEE);
    if (stored == null) {
      return TaskAssignee.anyone();
    }
    return TaskAssignee.ofKey(stored.s());
  }

  private static Optional<TaskClaim> claimOf(
      Map<String, AttributeValue> item) {
    AttributeValue person = item.get(CLAIMED_BY);
    if (person == null) {
      return Optional.empty();
    }
    return Optional.of(new TaskClaim(new PersonId(person.s()),
        Instant.parse(item.get(CLAIMED_AT).s())));
  }

  private static Optional<Instant> dueOf(Map<String, AttributeValue> item) {
    return Optional.ofNullable(item.get(DUE_AT)).map(AttributeValue::s)
        .map(Instant::parse);
  }
}
