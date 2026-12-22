package dev.processplatform.task.core.domain.model;

import java.util.Objects;

/**
 * O que o entrypoint sabe de um pedido de escrita da API: a chave de
 * idempotência, o hash do pedido e a correlação.
 *
 * <p>
 * NOTE: o autor não vem daqui, porque o id interno da pessoa só se conhece
 * pela consulta ao {@code access} que o caso de uso faz (ADR 0033).
 */
public record CommandRequest(IdempotencyKey key, String requestHash,
    String correlationId) {

  public CommandRequest {
    Objects.requireNonNull(key, "key");
    Texts.require(requestHash, "o resumo do pedido");
    Texts.require(correlationId, "a correlação");
  }

  public CommandContext by(Actor actor) {
    return new CommandContext(actor, key, requestHash, correlationId);
  }
}
