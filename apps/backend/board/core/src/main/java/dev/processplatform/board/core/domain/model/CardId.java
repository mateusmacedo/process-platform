package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record CardId(String value) {

  public CardId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do cartão não pode ser vazio");
    }
  }
}
