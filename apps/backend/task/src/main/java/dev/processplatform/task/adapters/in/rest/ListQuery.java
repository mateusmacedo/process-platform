package dev.processplatform.task.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskState;

/**
 * Os parâmetros comuns das listas de tarefas, com o parâmetro vazio valendo
 * como ausente.
 */
final class ListQuery {

  private static final String UNKNOWN_STATE = "Estado de tarefa desconhecido."
      + " Use open, blocked, decided, superseded, closed ou expired.";

  private ListQuery() {
  }

  static Optional<TaskState> stateOf(String state) {
    return given(state).map(named -> TaskState.of(named)
        .orElseThrow(() -> TaskError.invalidInput(UNKNOWN_STATE)));
  }

  static Optional<String> given(String value) {
    if (value == null || value.isBlank()) {
      return Optional.empty();
    }
    return Optional.of(value);
  }
}
