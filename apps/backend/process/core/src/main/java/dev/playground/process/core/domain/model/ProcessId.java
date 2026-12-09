package dev.playground.process.core.domain.model;

import java.util.Objects;

public record ProcessId(String value) {

  public ProcessId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do processo não pode ser vazio");
    }
  }
}
