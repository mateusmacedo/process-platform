package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * O pedido da execução para abrir a tarefa de uma etapa que espera uma pessoa
 * ({@code task.dispatched.v1}): a tarefa, a execução e a ativação, o cartão e
 * o quadro, a versão do processo e a etapa com o que a pessoa pode fazer, quem
 * responde por ela, o prazo, quando há, a prioridade do desenho e os dados do
 * processo que a pessoa consulta.
 */
public record TaskDispatch(WorkspaceId workspace, TaskId task, RunId run,
    ActivationId activation, CardId card, BoardId board, ProcessRef process,
    String step, String stepName, TaskForm form, TaskCandidates candidates,
    Optional<Instant> dueAt, TaskPriority priority, ProcessData data) {

  public TaskDispatch {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(task, "task");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(activation, "activation");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(process, "process");
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(form, "form");
    Objects.requireNonNull(candidates, "candidates");
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(priority, "priority");
    Objects.requireNonNull(data, "data");
    if (!task.equals(TaskId.of(run, activation))) {
      throw new IllegalArgumentException(
          "a tarefa precisa ser a da ativação: " + task.value());
    }
  }

  /**
   * O pedido de um responsável só, com a prioridade padrão e sem dados do
   * processo.
   */
  public TaskDispatch(WorkspaceId workspace, TaskId task, RunId run,
      ActivationId activation, CardId card, BoardId board, ProcessRef process,
      String step, String stepName, TaskForm form, TaskAssignee assignee,
      Optional<Instant> dueAt) {
    this(workspace, task, run, activation, card, board, process, step,
        stepName, form, TaskCandidates.of(assignee), dueAt,
        TaskPriority.DEFAULT, ProcessData.NONE);
  }

  /** O pedido sem responsável nem prazo: qualquer membro com a permissão. */
  public TaskDispatch(WorkspaceId workspace, TaskId task, RunId run,
      ActivationId activation, CardId card, BoardId board, ProcessRef process,
      String step, String stepName, TaskForm form) {
    this(workspace, task, run, activation, card, board, process, step,
        stepName, form, TaskAssignee.anyone(), Optional.empty());
  }
}
