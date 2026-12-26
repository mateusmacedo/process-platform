package dev.processplatform.task.core.domain.model;

/**
 * Por que a etapa da tarefa fechou sem a decisão da pessoa
 * ({@code task.withdrawn.v1}): uma exceção interruptiva acionada pelo
 * workflow ({@code interrupted}), o fim do caminho em que ela estava
 * ({@code path_ended}), o Fim de término que encerrou o nível dela
 * ({@code terminated}), o prazo da própria tarefa, que a deixa vencida
 * ({@code expired}), o cancelamento da tarefa avulsa por quem conduz a
 * execução ({@code cancelled}), ou a condição de conclusão da etapa que se
 * repete, que encerrou o conjunto com esta instância aberta
 * ({@code completion_condition}).
 */
public enum WithdrawalReason {
  INTERRUPTED("interrupted"),
  PATH_ENDED("path_ended"),
  TERMINATED("terminated"),
  EXPIRED("expired"),
  CANCELLED("cancelled"),
  COMPLETION_CONDITION("completion_condition");

  private final String value;

  WithdrawalReason(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
