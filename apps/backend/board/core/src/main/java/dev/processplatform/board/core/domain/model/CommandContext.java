package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * O pedido de escrita com o autor já conhecido: o que o adaptador grava na
 * mesma transação da mudança (idempotência, outbox e histórico, ADR 0032 e
 * ADR 0037). A causa dos fatos é a chave de idempotência, menos na resposta
 * que o {@code board} dá a um pedido antigo, como a admissão da espera por
 * vaga, que leva o {@code eventId} do pedido ({@code causationId}) sob uma
 * chave própria. A {@code chain} é a corrente de automações
 * ({@link ChainLink}),
 * e carimba cada fato do pedido.
 */
public record CommandContext(Actor actor, IdempotencyKey idempotencyKey,
    String requestHash, String correlationId, String causationId,
    ChainLink chain) {

  public CommandContext {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(causationId, "causationId");
    Objects.requireNonNull(chain, "chain");
  }

  /**
   * O contexto sem corrente de automação, com a causa na chave de idempotência.
   */
  public CommandContext(Actor actor, IdempotencyKey idempotencyKey,
      String requestHash, String correlationId, String causationId) {
    this(actor, idempotencyKey, requestHash, correlationId, causationId,
        ChainLink.person());
  }

  /** O contexto cuja causa é a própria chave de idempotência, de uma pessoa. */
  public CommandContext(Actor actor, IdempotencyKey idempotencyKey,
      String requestHash, String correlationId) {
    this(actor, idempotencyKey, requestHash, correlationId,
        idempotencyKey.value(), ChainLink.person());
  }
}
