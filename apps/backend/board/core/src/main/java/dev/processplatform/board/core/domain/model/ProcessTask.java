package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * A tarefa humana como o serviço {@code task} a informa ao {@code board}, só
 * com o que a delegação e o cartão filho precisam: a execução, o cartão dono,
 * o nome da etapa, o estado, como a etapa se resolve e se algum campo dela é
 * obrigatório.
 */
public record ProcessTask(TaskId id, RunId run, CardId card, String stepName,
    TaskState state, TaskResolution resolution, boolean requiredFields) {

  public ProcessTask {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(resolution, "resolution");
    stepName = stepName == null ? "" : stepName;
  }

  /** A tarefa de uma etapa que só pede para ser concluída. */
  public ProcessTask(TaskId id, RunId run, CardId card, String stepName,
      TaskState state) {
    this(id, run, card, stepName, state, TaskResolution.COMPLETE, false);
  }

  /**
   * Diz se a etapa pede algo que só uma pessoa dá: uma escolha ou um campo
   * obrigatório.
   */
  public boolean needsInput() {
    return resolution != TaskResolution.COMPLETE || requiredFields;
  }

  /** Diz se a etapa ainda espera a decisão: aberta ou bloqueada pela pausa. */
  public boolean isPending() {
    return state == TaskState.OPEN || state == TaskState.BLOCKED;
  }
}
