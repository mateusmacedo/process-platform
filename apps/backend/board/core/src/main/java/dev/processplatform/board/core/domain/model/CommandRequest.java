package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * O que o entrypoint sabe de um pedido de escrita: a chave de idempotência, o
 * hash do pedido, que distingue a repetição do reuso da chave com outro corpo,
 * a correlação e, quando o pedido é o efeito de uma automação, a corrente dela
 * ({@link ChainLink}).
 *
 * <p>
 * NOTE: o autor não vem daqui, porque o id interno da pessoa só se conhece
 * pela consulta ao {@code access} que o caso de uso já faz (ADR 0033).
 */
public record CommandRequest(IdempotencyKey idempotencyKey, String requestHash,
    String correlationId, ChainLink chain) {

  public CommandRequest {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    requireText(requestHash, "requestHash");
    requireText(correlationId, "correlationId");
    Objects.requireNonNull(chain, "chain");
  }

  /** O pedido de uma pessoa ou de integração, sem corrente de automação. */
  public CommandRequest(IdempotencyKey idempotencyKey, String requestHash,
      String correlationId) {
    this(idempotencyKey, requestHash, correlationId, ChainLink.person());
  }

  /**
   * A causa do efeito de uma automação é o evento que a acionou; a do pedido de
   * uma pessoa é a própria chave de idempotência.
   */
  public CommandContext by(Actor actor) {
    String causation = chain.eventId() == null
        ? idempotencyKey.value()
        : chain.eventId();
    return new CommandContext(actor, idempotencyKey, requestHash,
        correlationId, causation, chain);
  }

  private static void requireText(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " não pode ser vazio");
    }
  }
}
