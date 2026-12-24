package dev.processplatform.access.core.domain.model;

import java.util.Objects;

public record GroupId(String value) {

  public GroupId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do agrupamento não pode ser vazio");
    }
  }
}
