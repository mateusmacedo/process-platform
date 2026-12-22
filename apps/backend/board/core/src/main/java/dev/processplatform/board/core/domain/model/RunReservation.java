package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A execução principal do cartão, reservada pelo {@code board} quando pediu o
 * início: o vínculo e a versão dele, fixos até a execução acabar, a versão do
 * processo, como começou e o pedido que a reservou (o autor, como os fatos o
 * registram, e a chave de idempotência dele), e a revisão da execução do
 * último pedido de marco que o cartão respondeu ({@code milestoneVersion},
 * zero antes do primeiro).
 */
public record RunReservation(RunId run, BindingKey binding, int bindingVersion,
    ProcessVersionRef process, RunTrigger trigger, String requestedBy,
    IdempotencyKey requestKey, Instant reservedAt, long milestoneVersion) {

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
    if (milestoneVersion < 0) {
      throw new IllegalArgumentException(
          "a revisão do marco não pode ser negativa: " + milestoneVersion);
    }
  }

  /** A reserva nova, antes de qualquer pedido de marco. */
  public RunReservation(RunId run, BindingKey binding, int bindingVersion,
      ProcessVersionRef process, RunTrigger trigger, String requestedBy,
      IdempotencyKey requestKey, Instant reservedAt) {
    this(run, binding, bindingVersion, process, trigger, requestedBy,
        requestKey, reservedAt, 0);
  }

  /**
   * Diz se o cartão já respondeu um pedido de marco de revisão mais nova da
   * execução; a revisão zero é a desconhecida, que nunca é mais velha.
   */
  public boolean answeredAfter(long runVersion) {
    return runVersion > 0 && milestoneVersion > runVersion;
  }

  /** A reserva com a revisão do pedido de marco respondido, se mais nova. */
  public RunReservation answering(long runVersion) {
    if (runVersion <= milestoneVersion) {
      return this;
    }
    return new RunReservation(run, binding, bindingVersion, process, trigger,
        requestedBy, requestKey, reservedAt, runVersion);
  }

  /** Diz se a reserva nasceu do mesmo pedido: o mesmo autor e a mesma chave. */
  public boolean madeBy(CommandContext context) {
    return requestedBy.equals(context.actor().value())
        && requestKey.equals(context.idempotencyKey());
  }
}
