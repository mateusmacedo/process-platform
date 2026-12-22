package dev.processplatform.integration.core.domain.model;

/** A pessoa que fez o pedido, pelo id interno que o {@code access} devolve. */
public record PersonId(String value) {

  public PersonId {
    value = Identifier.of(value, "a pessoa");
  }
}
