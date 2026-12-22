package dev.processplatform.task.core.domain.model;

import java.util.Objects;

/**
 * O pedido de escrita com o autor já conhecido: o que o adaptador grava na
 * mesma transação da mudança (idempotência e outbox, ADR 0032). Numa
 * mensagem, a chave é o {@code eventId} dela.
 */
public record CommandContext(Actor actor, IdempotencyKey key,
    String requestHash, String correlationId) {

  public CommandContext {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(key, "key");
    Texts.require(requestHash, "o resumo do pedido");
    Texts.require(correlationId, "a correlação");
  }
}
