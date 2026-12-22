package dev.processplatform.task.core.domain.model;

import java.util.Optional;

/**
 * O estado da tarefa: aberta à decisão, bloqueada pela pausa da execução,
 * decidida (à espera do workflow), superada (o workflow recusou a decisão
 * porque a execução acabou ou a etapa já tinha sido resolvida), fechada pelo
 * fim da execução ou vencida pelo prazo. Superada, fechada e vencida são
 * finais.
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

  public boolean isFinal() {
    return this == SUPERSEDED || this == CLOSED || this == EXPIRED;
  }

  /** O estado com esse nome; vazio quando o nome não é de nenhum. */
  public static Optional<TaskState> of(String value) {
    for (TaskState state : values()) {
      if (state.value.equals(value)) {
        return Optional.of(state);
      }
    }
    return Optional.empty();
  }
}
