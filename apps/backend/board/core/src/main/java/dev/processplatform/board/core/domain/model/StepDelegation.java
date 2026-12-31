package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * A etapa que o cartão filho executa para a execução do cartão dono: a tarefa
 * do serviço {@code task}, o dono e a execução dele. O elo vale enquanto o
 * filho está nas colunas; arquivado, ele o perde ({@link CardArchiving}).
 */
public record StepDelegation(TaskId task, CardId owner, RunId run,
    boolean ended) {

  public StepDelegation {
    Objects.requireNonNull(task, "task");
    Objects.requireNonNull(owner, "owner");
    Objects.requireNonNull(run, "run");
  }

  public StepDelegation(TaskId task, CardId owner, RunId run) {
    this(task, owner, run, false);
  }

  /** O elo de uma execução que acabou antes de a decisão da tarefa chegar. */
  public StepDelegation endedWithRun() {
    return new StepDelegation(task, owner, run, true);
  }

  public boolean holds(TaskId candidate) {
    return task.equals(candidate);
  }
}
