package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record ColumnId(String value) {

  public ColumnId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do coluna não pode ser vazio");
    }
  }
}
