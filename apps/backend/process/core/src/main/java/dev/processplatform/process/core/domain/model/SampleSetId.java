package dev.processplatform.process.core.domain.model;

import java.util.Objects;

public record SampleSetId(String value) {

  public SampleSetId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException(
          "o id do conjunto de exemplo não pode ser vazio");
    }
  }
}
