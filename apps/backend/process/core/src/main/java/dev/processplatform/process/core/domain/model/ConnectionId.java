package dev.processplatform.process.core.domain.model;

import java.util.Objects;

public record ConnectionId(String value) {

  public ConnectionId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id da conexão não pode ser vazio");
    }
  }
}
