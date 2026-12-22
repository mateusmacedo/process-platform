package dev.processplatform.task.core.domain.model;

/**
 * Por que a etapa da tarefa fechou sem a decisão da pessoa
 * ({@code task.withdrawn.v1}): uma exceção interruptiva acionada pelo
 * workflow ({@code interrupted}), o fim do caminho em que ela estava
 * ({@code path_ended}) ou o prazo da própria tarefa, que a deixa vencida
 * ({@code expired}).
 */
public enum WithdrawalReason {
  INTERRUPTED("interrupted"),
  PATH_ENDED("path_ended"),
  EXPIRED("expired");

  private final String value;

  WithdrawalReason(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
