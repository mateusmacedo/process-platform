package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * A causa e a correlação de um fato quando não são as do comando que o grava
 * (ADR 0032): a resposta a um pedido de marco leva o {@code eventId} e a
 * correlação do próprio pedido, mesmo quando sai na transação de outro
 * pedido, como a recusa da espera substituída ou a admissão da espera.
 */
public record Causation(String causationId, String correlationId) {

  public Causation {
    Objects.requireNonNull(causationId, "causationId");
    Objects.requireNonNull(correlationId, "correlationId");
  }
}
