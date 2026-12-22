package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record CardTypeId(String value) {

  public CardTypeId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do tipo de cartão não pode ser vazio");
    }
  }
}
