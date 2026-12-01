package dev.playground.access.core.access.domain.model;

import java.util.Objects;

public record WorkspaceId(String value) {

  public WorkspaceId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do workspace não pode ser vazio");
    }
  }
}
