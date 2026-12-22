package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record AutomationId(String value) {

  public AutomationId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id da automação não pode ser vazio");
    }
  }
}
