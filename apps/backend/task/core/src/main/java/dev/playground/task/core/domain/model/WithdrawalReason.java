package dev.playground.task.core.domain.model;

/**
 * Por que a etapa da tarefa fechou sem a decisão da pessoa
 * ({@code task.withdrawn.v1}): uma exceção interruptiva acionada pelo
 * workflow ou o prazo da etapa ({@code interrupted}), ou o fim do caminho em
 * que ela estava ({@code path_ended}).
 */
public enum WithdrawalReason {
  INTERRUPTED("interrupted"),
  PATH_ENDED("path_ended");

  private final String value;

  WithdrawalReason(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
