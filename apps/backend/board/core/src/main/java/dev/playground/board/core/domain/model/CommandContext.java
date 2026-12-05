package dev.playground.board.core.domain.model;

import java.util.Objects;

/**
 * O pedido de escrita com o autor já conhecido: o que o adaptador grava na
 * mesma transação da mudança (idempotência, outbox e histórico, ADR 0032 e
 * ADR 0037).
 */
public record CommandContext(Actor actor, IdempotencyKey idempotencyKey,
    String requestHash, String correlationId) {

  public CommandContext {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(correlationId, "correlationId");
  }
}
