package dev.processplatform.board.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitEnded;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitExpired;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitJoined;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitRetried;
import dev.processplatform.board.core.domain.model.CardFact.CapacityWaitStarted;

/**
 * A espera do cartão por vaga na coluna do marco (ADR 0042): começa quando o
 * marco encontra a coluna cheia pelo limite rígido, junta os pedidos seguintes
 * da mesma coluna, vence no prazo, volta ao fim da fila pela nova tentativa e
 * acaba com o desfecho, que responde a cada pedido, na ordem de chegada.
 */
public final class CardCapacityWaits {

  public static final String ADMITTED = "admitted";
  public static final String RUN_CLOSED = "run_closed";
  public static final String SUPERSEDED = "superseded";

  /** A resposta que o desfecho dá a um pedido da espera. */
  @FunctionalInterface
  private interface Answer {

    Change<Card> apply(Card card, CardMilestones.Target target,
        Causation cause);
  }

  private CardCapacityWaits() {
  }

  /**
   * O cartão esperando vaga na coluna do marco, do instante da mudança até o
   * prazo, pelo pedido {@code request} e com a correlação dele.
   */
  public static Change<Card> start(Card card, CardMilestones.Target target,
      IdempotencyKey request, String correlationId, Duration timeout,
      Authorship by) {
    Instant deadline = by.at().plus(timeout);
    CapacityWait wait = new CapacityWait(target.column(), target.milestone(),
        target.run(), card.id(), request, correlationId, by.at(), deadline,
        CapacityWait.State.WAITING);
    return Change.of(card.withCapacityWait(Optional.of(wait)),
        new CapacityWaitStarted(by.occurrence(card.id().value()),
            target.run().value(), target.milestone(),
            target.column().value(), deadline.toString()));
  }

  /**
   * O pedido da mesma coluna entra na espera, depois dos anteriores, sem mudar
   * a chegada, o prazo nem o estado dela.
   */
  public static Change<Card> join(Card card, CardMilestones.Request request,
      Authorship by) {
    CapacityWait wait = require(card);
    return Change.of(card.withCapacityWait(Optional.of(wait.joined(request))),
        new CapacityWaitJoined(by.occurrence(card.id().value()),
            wait.run().value(), request.milestone(), wait.column().value()));
  }

  /**
   * O pedido novo da execução da espera vencida, para a coluna dela: a espera
   * volta ao fim da fila com o prazo contado de novo, como na nova tentativa
   * ({@link #retry}), e o pedido entra nela ({@link #join}).
   */
  public static Change<Card> requeueWith(Card card,
      CardMilestones.Request request, Duration timeout, Authorship by) {
    return retry(card, timeout, by)
        .andThen(requeued -> join(requeued, request, by));
  }

  /** O cartão com a espera vencida, fora da fila. */
  public static Change<Card> expire(Card card, Authorship by) {
    CapacityWait wait = card.capacityWait()
        .filter(CapacityWait::isWaiting).orElseThrow(
            () -> new IllegalStateException(
                "o cartão não tem espera na fila: " + card.id().value()));
    return Change.of(card.withCapacityWait(Optional.of(wait.expired())),
        new CapacityWaitExpired(by.occurrence(card.id().value()),
            wait.run().value(), wait.milestone(), wait.column().value()));
  }

  /**
   * A espera vencida de volta ao fim da fila, com o prazo contado de novo; o
   * cartão sem espera vencida recusa com {@code capacity_wait_not_expired}.
   */
  public static Change<Card> retry(Card card, Duration timeout,
      Authorship by) {
    CapacityWait wait = card.capacityWait()
        .filter(CapacityWait::isExpired)
        .orElseThrow(() -> BoardError.capacityWaitNotExpired(Card.THE_CARD
            + card.title() + " não tem espera por vaga vencida para tentar"
            + " de novo."));
    Instant deadline = by.at().plus(timeout);
    return Change.of(
        card.withCapacityWait(Optional.of(wait.requeued(by.at(), deadline))),
        new CapacityWaitRetried(by.occurrence(card.id().value()),
            wait.run().value(), wait.milestone(), wait.column().value(),
            deadline.toString()));
  }

  /** O cartão sem a espera, com o desfecho dela no histórico e sem resposta. */
  public static Change<Card> end(Card card, String outcome, Authorship by) {
    CapacityWait wait = require(card);
    return Change.of(card.withCapacityWait(Optional.empty()),
        new CapacityWaitEnded(by.occurrence(card.id().value()),
            wait.run().value(), wait.milestone(), wait.column().value(),
            outcome));
  }

  /**
   * O cartão entrou na coluna da espera: ela acaba, e cada pedido responde
   * {@code applied}, na ordem, com a própria causa.
   */
  public static Change<Card> admit(Card card, Authorship by) {
    return answered(card, ADMITTED, (settled, target,
        cause) -> CardMilestones.applied(settled, target, cause, by), by);
  }

  /**
   * O quadro recusou a entrada na coluna da espera: ela acaba com o código da
   * regra, e cada pedido responde {@code refused} com ele.
   */
  public static Change<Card> refused(Card card, String reason,
      Authorship by) {
    return answered(card, reason, (settled, target,
        cause) -> CardMilestones.refused(settled, target, reason, cause, by),
        by);
  }

  /**
   * O pedido de outra coluna substitui a espera: ela acaba, e cada pedido
   * responde {@code refused} com {@code milestone_superseded}.
   */
  public static Change<Card> supersede(Card card, Authorship by) {
    return answered(card, SUPERSEDED,
        (settled, target, cause) -> CardMilestones.refused(settled, target,
            CardMilestones.SUPERSEDED, cause, by),
        by);
  }

  private static Change<Card> answered(Card card, String outcome,
      Answer answer, Authorship by) {
    CapacityWait wait = require(card);
    Change<Card> change = end(card, outcome, by);
    for (CardMilestones.Request request : wait.requests()) {
      CardMilestones.Target target = wait.targetOf(request);
      change = change.andThen(
          settled -> answer.apply(settled, target, request.cause()));
    }
    return change;
  }

  private static CapacityWait require(Card card) {
    return card.capacityWait().orElseThrow(
        () -> new IllegalStateException(
            "o cartão não tem espera por vaga: " + card.id().value()));
  }
}
