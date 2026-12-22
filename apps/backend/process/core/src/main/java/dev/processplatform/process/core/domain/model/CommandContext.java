package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * Quem pede, a chave de idempotência e o resumo do pedido (método, caminho e
 * corpo), para o recibo reconhecer a repetição do mesmo pedido.
 */
public record CommandContext(PersonId actor, IdempotencyKey key,
    String requestHash) {

  public CommandContext {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(requestHash, "requestHash");
  }
}
