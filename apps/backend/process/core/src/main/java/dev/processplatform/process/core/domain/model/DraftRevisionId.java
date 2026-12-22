package dev.processplatform.process.core.domain.model;

import java.util.Objects;

public record DraftRevisionId(String value) {

  public DraftRevisionId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id da revisão do rascunho não pode ser vazio");
    }
  }
}
