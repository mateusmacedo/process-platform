package dev.processplatform.board.core.domain.model;

import java.util.Objects;

public record AttachmentId(String value) {

  public AttachmentId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do anexo não pode ser vazio");
    }
  }
}
