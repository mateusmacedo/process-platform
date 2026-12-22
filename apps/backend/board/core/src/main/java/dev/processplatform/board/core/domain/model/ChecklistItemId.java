package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record ChecklistItemId(String value) {

  public ChecklistItemId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do item do checklist não pode ser vazio");
    }
  }
}
