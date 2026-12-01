package dev.playground.access.core.access.domain.model;

import java.util.Objects;

/**
 * Identificador interno da pessoa. É ele, e não o {@code sub} do provedor de
 * identidade, que os dados de negócio guardam (ADR 0021).
 */
public record PersonId(String value) {

  public PersonId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id da pessoa não pode ser vazio");
    }
  }
}
