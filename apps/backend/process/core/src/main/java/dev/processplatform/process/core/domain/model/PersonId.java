package dev.processplatform.process.core.domain.model;

import java.util.Objects;

public record PersonId(String value) {

  public PersonId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id da pessoa não pode ser vazio");
    }
  }
}
