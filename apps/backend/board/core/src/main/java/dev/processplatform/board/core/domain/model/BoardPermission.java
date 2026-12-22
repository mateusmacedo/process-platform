package dev.processplatform.board.core.domain.model;

import java.util.Optional;

/**
 * Permissões do catálogo do {@code access} que valem para quadros e cartões,
 * inclusive a de iniciar a execução de um processo no cartão.
 */
public enum BoardPermission {
  READ("boards:read"),
  CREATE("boards:create"),
  UPDATE("boards:update"),
  DELETE("boards:delete"),
  START_EXECUTIONS("executions:start"),
  COMPLETE_TASKS("tasks:complete");

  private final String value;

  BoardPermission(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A permissão de quadros com esse nome; vazia para as de outros serviços. */
  public static Optional<BoardPermission> of(String value) {
    for (BoardPermission permission : values()) {
      if (permission.value.equals(value)) {
        return Optional.of(permission);
      }
    }
    return Optional.empty();
  }
}
