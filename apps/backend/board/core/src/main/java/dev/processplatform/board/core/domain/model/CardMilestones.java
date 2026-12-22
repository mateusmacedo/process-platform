package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.CardFact.MilestoneApplied;
import dev.processplatform.board.core.domain.model.CardFact.MilestoneRefused;

/**
 * O marco que a execução do cartão alcançou: o {@code board} leva o cartão à
 * coluna que a versão fixada do vínculo liga ao marco e responde ao
 * {@code run}, aplicado ou recusado, com a causa do pedido respondido.
 */
public final class CardMilestones {

  public static final String COLUMN_REMOVED = "column_removed";
  public static final String CARD_ARCHIVED = "card_archived";
  public static final String SUPERSEDED = "milestone_superseded";

  private CardMilestones() {
  }

  /** O marco pedido pela execução para o cartão e a coluna dele no vínculo. */
  public record Target(RunId run, String milestone, ColumnId column) {

    public Target {
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(milestone, "milestone");
      Objects.requireNonNull(column, "column");
    }
  }

  /**
   * Um pedido de marco ({@code card.milestone-requested.v1}): o marco, o
   * {@code eventId} do pedido e a correlação dele, que a resposta leva.
   */
  public record Request(String milestone, IdempotencyKey eventId,
      String correlationId) {

    public Request {
      Objects.requireNonNull(milestone, "milestone");
      Objects.requireNonNull(eventId, "eventId");
      Objects.requireNonNull(correlationId, "correlationId");
    }

    /** A causa da resposta a este pedido. */
    public Causation cause() {
      return new Causation(eventId.value(), correlationId);
    }
  }

  /**
   * Diz se a execução ainda segura o cartão: só ela pede marco para ele, e a
   * reserva só é liberada pelo encerramento dela.
   */
  public static boolean heldBy(Card card, RunId run) {
    return card.run().map(reservation -> reservation.run().equals(run))
        .orElse(false);
  }

  /**
   * Diz se o pedido chegou depois de o cartão responder um pedido de revisão
   * mais nova da mesma execução: a entrega fora de ordem da fila (ADR 0032).
   */
  public static boolean answeredAfter(Card card, long runVersion) {
    return card.run()
        .filter(reservation -> reservation.answeredAfter(runVersion))
        .isPresent();
  }

  /**
   * O cartão com a revisão da execução do pedido de marco que ele respondeu,
   * para o pedido mais velho que chegar depois responder superado.
   */
  public static Change<Card> noted(Card card, long runVersion) {
    return Change.none(card.run()
        .map(reservation -> card
            .withRun(Optional.of(reservation.answering(runVersion))))
        .orElse(card));
  }

  /** O cartão, movido ou não, com o marco aplicado, causado pelo pedido. */
  public static Change<Card> applied(Card card, Target target,
      Causation cause, Authorship by) {
    return Change.of(card,
        new MilestoneApplied(by.occurrence(card.id().value()).causedBy(cause),
            target.run().value(), card.id().value(), target.milestone(),
            MilestoneApplied.APPLIED, target.column().value()));
  }

  /**
   * O cartão, sem movimento, com o marco recusado pelo código da regra,
   * causado pelo pedido.
   */
  public static Change<Card> refused(Card card, Target target, String reason,
      Causation cause, Authorship by) {
    return Change.of(card,
        new MilestoneRefused(by.occurrence(card.id().value()).causedBy(cause),
            target.run().value(), card.id().value(), target.milestone(),
            MilestoneRefused.REFUSED, target.column().value(), reason));
  }
}
