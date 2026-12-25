package dev.processplatform.process.core.domain.model;

import java.util.Objects;

public record PartnerId(String value) {

  public PartnerId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do parceiro não pode ser vazio");
    }
  }
}
