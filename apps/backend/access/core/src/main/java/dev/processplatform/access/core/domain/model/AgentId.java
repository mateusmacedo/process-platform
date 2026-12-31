package dev.processplatform.access.core.domain.model;

import java.util.Objects;

public record AgentId(String value) {

  public AgentId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id do agente não pode ser vazio");
    }
  }
}
