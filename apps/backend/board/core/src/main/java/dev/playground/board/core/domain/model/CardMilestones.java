package dev.playground.board.core.domain.model;

import dev.playground.board.core.domain.model.CardFact.MilestoneApplied;
import dev.playground.board.core.domain.model.CardFact.MilestoneRefused;
import java.util.Objects;

/**
 * O marco que a execução do cartão alcançou: o {@code board} leva o cartão
 * para a coluna que a versão do vínculo fixada na reserva liga ao marco e
 * responde ao {@code run} com o marco aplicado ou recusado, com o código da
 * regra que recusou.
 */
public final class CardMilestones {

  public static final String COLUMN_REMOVED = "column_removed";
  public static final String CARD_ARCHIVED = "card_archived";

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
   * Diz se a execução ainda segura o cartão: só ela pede marco para ele, e a
   * reserva só é liberada pelo encerramento dela.
   */
  public static boolean heldBy(Card card, RunId run) {
    return card.run().map(reservation -> reservation.run().equals(run))
        .orElse(false);
  }

  /** O cartão, movido ou não, com o marco aplicado. */
  public static Change<Card> applied(Card card, Target target, Authorship by) {
    return Change.of(card,
        new MilestoneApplied(by.occurrence(card.id().value()),
            target.run().value(), card.id().value(), target.milestone(),
            MilestoneApplied.APPLIED, target.column().value()));
  }

  /** O cartão, sem movimento, com o marco recusado pelo código da regra. */
  public static Change<Card> refused(Card card, Target target, String reason,
      Authorship by) {
    return Change.of(card,
        new MilestoneRefused(by.occurrence(card.id().value()),
            target.run().value(), card.id().value(), target.milestone(),
            MilestoneRefused.REFUSED, target.column().value(), reason));
  }
}
