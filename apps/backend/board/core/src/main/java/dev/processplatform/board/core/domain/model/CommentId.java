package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record CommentId(String value) {

  public CommentId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do comentário não pode ser vazio");
    }
  }
}
