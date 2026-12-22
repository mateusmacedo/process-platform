package dev.processplatform.board.core.domain.model;

import java.util.Optional;

/**
 * Como a etapa da tarefa se resolve, como o serviço {@code task} a informa:
 * concluindo ({@code complete}) ou escolhendo por onde seguir
 * ({@code choose}).
 */
public enum TaskResolution {
  COMPLETE("complete"),
  CHOOSE("choose");

  private final String value;

  TaskResolution(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<TaskResolution> of(String value) {
    for (TaskResolution resolution : values()) {
      if (resolution.value.equals(value)) {
        return Optional.of(resolution);
      }
    }
    return Optional.empty();
  }
}
