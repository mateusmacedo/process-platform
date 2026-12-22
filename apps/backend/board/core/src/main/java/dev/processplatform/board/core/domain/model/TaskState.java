package dev.processplatform.board.core.domain.model;

import java.util.Optional;

/**
 * O estado da tarefa como o serviço {@code task} o informa: aberta, bloqueada
 * pela pausa da execução, decidida, superada, fechada ou vencida pelo prazo.
 */
public enum TaskState {
  OPEN("open"),
  BLOCKED("blocked"),
  DECIDED("decided"),
  SUPERSEDED("superseded"),
  CLOSED("closed"),
  EXPIRED("expired");

  private final String value;

  TaskState(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<TaskState> of(String value) {
    for (TaskState state : values()) {
      if (state.value.equals(value)) {
        return Optional.of(state);
      }
    }
    return Optional.empty();
  }
}
