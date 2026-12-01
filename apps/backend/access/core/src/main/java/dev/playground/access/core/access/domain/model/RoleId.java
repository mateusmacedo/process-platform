package dev.playground.access.core.access.domain.model;

import java.util.Objects;

public record RoleId(String value) {

  public RoleId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do papel não pode ser vazio");
    }
  }
}
