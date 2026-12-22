package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * A execução reservada no cartão; o serviço {@code run} a usa como
 * {@code workflowId}, e o motor recusa um segundo início com o mesmo valor.
 */
public record RunId(String value) {

  public RunId {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("o id da execução não é vazio");
    }
  }
}
