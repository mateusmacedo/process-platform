package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A espera do cartão por vaga na coluna do marco (ADR 0042), com os pedidos
 * daquela coluna na ordem de chegada (o primeiro a abriu). A {@code waiting}
 * está na fila; a {@code expired} saiu pelo prazo e volta pela nova tentativa.
 */
public record CapacityWait(ColumnId column, RunId run, CardId card,
    List<CardMilestones.Request> requests, Instant since, Instant deadline,
    State state) {

  /** Se a espera está na fila ou saiu dela pelo prazo. */
  public enum State {
    WAITING("waiting"),
    EXPIRED("expired");

    private final String value;

    State(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    /** O estado com esse nome; vazio quando o nome é desconhecido. */
    public static Optional<State> of(String value) {
      for (State state : values()) {
        if (state.value.equals(value)) {
          return Optional.of(state);
        }
      }
      return Optional.empty();
    }
  }

  public CapacityWait {
    Objects.requireNonNull(column, "column");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(card, "card");
    requests = List.copyOf(requests);
    Objects.requireNonNull(since, "since");
    Objects.requireNonNull(deadline, "deadline");
    Objects.requireNonNull(state, "state");
    if (requests.isEmpty()) {
      throw new IllegalArgumentException(
          "a espera nasce de um pedido de marco: " + card.value());
    }
    if (deadline.isBefore(since)) {
      throw new IllegalArgumentException(
          "o prazo da espera não vem antes da chegada: " + card.value());
    }
  }

  /** A espera aberta por um pedido só. */
  public CapacityWait(ColumnId column, String milestone, RunId run,
      CardId card, IdempotencyKey request, String correlationId,
      Instant since, Instant deadline, State state) {
    this(column, run, card,
        List.of(new CardMilestones.Request(milestone, request, correlationId)),
        since, deadline, state);
  }

  /** O pedido que abriu a espera. */
  public CardMilestones.Request opening() {
    return requests.get(0);
  }

  /** O marco do pedido que abriu a espera. */
  public String milestone() {
    return opening().milestone();
  }

  public boolean isWaiting() {
    return state == State.WAITING;
  }

  public boolean isExpired() {
    return state == State.EXPIRED;
  }

  /** Diz se a espera saiu da fila pelo prazo e é da execução dada. */
  public boolean isExpiredOf(RunId candidate) {
    return isExpired() && run.equals(candidate);
  }

  /** Diz se a espera ainda na fila passou do prazo no instante dado. */
  public boolean isOverdueAt(Instant now) {
    return isWaiting() && !now.isBefore(deadline);
  }

  /** Diz se algum pedido da espera é o mesmo pedido de marco. */
  public boolean answers(IdempotencyKey candidate) {
    for (CardMilestones.Request request : requests) {
      if (request.eventId().equals(candidate)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Diz se as duas são a mesma entrada na fila da coluna: as duas na fila, do
   * mesmo cartão, na mesma coluna e com a mesma chegada, mesmo que uma tenha
   * pedidos a mais.
   */
  public boolean isSameEntry(CapacityWait other) {
    return isWaiting() && other.isWaiting() && column.equals(other.column)
        && card.equals(other.card) && since.equals(other.since);
  }

  /** O marco do pedido como o alvo da resposta. */
  public CardMilestones.Target targetOf(CardMilestones.Request request) {
    return new CardMilestones.Target(run, request.milestone(), column);
  }

  CapacityWait joined(CardMilestones.Request request) {
    List<CardMilestones.Request> all = new ArrayList<>(requests);
    all.add(request);
    return new CapacityWait(column, run, card, all, since, deadline, state);
  }

  CapacityWait expired() {
    return new CapacityWait(column, run, card, requests, since, deadline,
        State.EXPIRED);
  }

  CapacityWait requeued(Instant arrival, Instant newDeadline) {
    return new CapacityWait(column, run, card, requests, arrival, newDeadline,
        State.WAITING);
  }
}
