package dev.playground.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A execução principal do cartão, reservada pelo {@code board} quando pediu o
 * início: o vínculo e a versão dele, fixos até a execução acabar, a versão do
 * processo, como começou e o pedido que a reservou (o autor, como os fatos o
 * registram, e a chave de idempotência dele).
 */
public record RunReservation(RunId run, BindingKey binding, int bindingVersion,
    ProcessVersionRef process, RunTrigger trigger, String requestedBy,
    IdempotencyKey requestKey, Instant reservedAt) {

  public RunReservation {
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(binding, "binding");
    Objects.requireNonNull(process, "process");
    Objects.requireNonNull(trigger, "trigger");
    Objects.requireNonNull(requestedBy, "requestedBy");
    Objects.requireNonNull(requestKey, "requestKey");
    Objects.requireNonNull(reservedAt, "reservedAt");
    if (bindingVersion < 1) {
      throw new IllegalArgumentException(
          "a versão do vínculo começa em 1: " + bindingVersion);
    }
  }

  /** Diz se a reserva nasceu do mesmo pedido: o mesmo autor e a mesma chave. */
  public boolean madeBy(CommandContext context) {
    return requestedBy.equals(context.actor().value())
        && requestKey.equals(context.idempotencyKey());
  }
}
