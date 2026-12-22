package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * O pedido de escrita com o autor já conhecido: o que o adaptador grava na
 * mesma transação da mudança (idempotência e outbox, ADR 0032). Numa
 * mensagem, a chave é o {@code eventId} dela. A cadeia é a da mensagem que
 * pediu a escrita (ADR 0047).
 */
public record CommandContext(Actor actor, IdempotencyKey key,
    String requestHash, String correlationId, CausalChain chain) {

  public CommandContext(Actor actor, IdempotencyKey key, String requestHash,
      String correlationId) {
    this(actor, key, requestHash, correlationId, CausalChain.person());
  }

  public CommandContext {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(key, "key");
    Texts.require(requestHash, "o resumo do pedido");
    Texts.require(correlationId, "a correlação");
    Objects.requireNonNull(chain, "chain");
  }
}
