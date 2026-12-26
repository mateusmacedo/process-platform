package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskTable.number;
import static dev.processplatform.task.persistence.TaskTable.text;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
import dev.processplatform.task.core.domain.model.TaskCandidates;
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
 * há. A chave do primeiro candidato fica em {@code assigneeKey}, a do
 * {@code gsi4}, e as de todos em {@code candidateKeys}, só quando são vários.
 * O item gravado antes dos vários candidatos lê com o único que tem, o gravado
 * antes do responsável, como a tarefa de qualquer membro, sem quem a assumiu e
 * sem prazo, e o gravado antes da prioridade, como o de prioridade padrão.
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
  private static final String CANDIDATES = "candidateKeys";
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
    String listed = listedAt(task);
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
    putFirst(item, workspace, task.candidates(), listed);
    putCandidates(item, task.candidates().keys());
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

  /** A chave de ordenação da tarefa nas listas e nas caixas. */
  static String listedAt(HumanTask task) {
    return task.state().value() + TaskTable.SEPARATOR
        + TaskTable.sortable(task.openedAt()) + TaskTable.SEPARATOR
        + task.id().value();
  }

  /** O lugar da tarefa na caixa do primeiro candidato; sem um, em nenhuma. */
  private static void putFirst(Map<String, AttributeValue> item,
      WorkspaceId workspace, TaskCandidates candidates, String listed) {
    if (candidates.isEmpty()) {
      return;
    }
    TaskAssignee first = candidates.assignees().get(0);
    item.put(TaskInbox.PARTITION_KEY,
        text(TaskTable.tasksOfAssignee(workspace, first)));
    item.put(TaskInbox.SORT_KEY, text(listed));
    item.put(ASSIGNEE, text(first.key()));
  }

  /**
   * WHY: a lista vazia é gravada: sem ela e sem o responsável, a leitura
   * tomaria a tarefa de ninguém pela gravada antes do responsável, que é de
   * qualquer membro.
   */
  private static void putCandidates(Map<String, AttributeValue> item,
      List<String> keys) {
    if (keys.size() == 1) {
      return;
    }
    List<AttributeValue> stored = new ArrayList<>();
    for (String key : keys) {
      stored.add(text(key));
    }
    item.put(CANDIDATES, AttributeValue.fromL(stored));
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
        candidatesOf(item), claimOf(item), dueOf(item), successorOf(item),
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

  private static TaskCandidates candidatesOf(
      Map<String, AttributeValue> item) {
    AttributeValue several = item.get(CANDIDATES);
    if (several != null) {
      return TaskCandidates.ofKeys(
          several.l().stream().map(AttributeValue::s).toList());
    }
    AttributeValue only = item.get(ASSIGNEE);
    if (only == null) {
      return TaskCandidates.anyone();
    }
    return TaskCandidates.of(TaskAssignee.ofKey(only.s()));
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
