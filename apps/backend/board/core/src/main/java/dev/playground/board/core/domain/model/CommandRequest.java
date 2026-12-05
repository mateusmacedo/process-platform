package dev.playground.board.core.domain.model;

import java.util.Objects;

/**
 * O que o entrypoint sabe de um pedido de escrita: a chave de idempotência, o
 * hash do pedido, que distingue a repetição do reuso da chave com outro corpo,
 * e a correlação.
 *
 * <p>
 * NOTE: o autor não vem daqui, porque o id interno da pessoa só se conhece
 * pela consulta ao {@code access} que o caso de uso já faz (ADR 0033).
 */
public record CommandRequest(IdempotencyKey idempotencyKey, String requestHash,
    String correlationId) {

  public CommandRequest {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    requireText(requestHash, "requestHash");
    requireText(correlationId, "correlationId");
  }

  public CommandContext by(Actor actor) {
    return new CommandContext(actor, idempotencyKey, requestHash,
        correlationId);
  }

  private static void requireText(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " não pode ser vazio");
    }
  }
}
