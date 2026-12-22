package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record LabelId(String value) {

  public LabelId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id da etiqueta não pode ser vazio");
    }
  }
}
