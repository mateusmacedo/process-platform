package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record BoardId(String value) {

  public BoardId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do quadro não pode ser vazio");
    }
  }
}
