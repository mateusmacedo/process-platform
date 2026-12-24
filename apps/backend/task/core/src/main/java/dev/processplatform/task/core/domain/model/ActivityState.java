package dev.processplatform.task.core.domain.model;

/**
 * O {@code state} da User Task no ciclo de vida de Activity do BPMN, derivado
 * do estado da tarefa: aberta à decisão, ou bloqueada pela pausa, está ativa;
 * decidida, concluída, e volta a ativa se o workflow recusar a decisão;
 * superada, fechada ou vencida, terminada.
 */
public enum ActivityState {
  ACTIVE("active"),
  COMPLETED("completed"),
  TERMINATED("terminated");

  private final String value;

  ActivityState(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  static ActivityState of(TaskState state) {
    return switch (state) {
      case OPEN, BLOCKED -> ACTIVE;
      case DECIDED -> COMPLETED;
      case SUPERSEDED, CLOSED, EXPIRED -> TERMINATED;
    };
  }
}
