package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * Um sinal para a espera por evento de uma execução (ADR 0043): o
 * identificador, que é a {@code Idempotency-Key} do pedido e que o motor usa
 * para não entregar o mesmo sinal duas vezes, a ativação que ele endereça e
 * o evento que ele traz.
 */
public record Signal(IdempotencyKey id, ActivationId activation,
    String eventName) {

  public Signal {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(activation, "activation");
    Texts.require(eventName, "o evento do sinal");
  }
}
