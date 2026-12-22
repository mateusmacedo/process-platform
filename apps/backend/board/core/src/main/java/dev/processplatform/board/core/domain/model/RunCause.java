package dev.processplatform.board.core.domain.model;

import java.util.Optional;

/**
 * Como a execução terminou, pelo {@code run.closed.v1}: percorreu o desenho até
 * um Fim ({@code completed}), foi cancelada ({@code cancelled}) ou falhou
 * ({@code failed}).
 */
public enum RunCause {
  COMPLETED("completed"),
  CANCELLED("cancelled"),
  FAILED("failed");

  private final String value;

  RunCause(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<RunCause> of(String value) {
    for (RunCause cause : values()) {
      if (cause.value.equals(value)) {
        return Optional.of(cause);
      }
    }
    return Optional.empty();
  }
}
