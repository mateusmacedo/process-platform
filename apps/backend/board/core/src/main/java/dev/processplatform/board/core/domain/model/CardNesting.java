package dev.processplatform.board.core.domain.model;

import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.CardParentChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;

/**
 * O cartão sob um pai do mesmo quadro, que conta os filhos diretos por coluna
 * ({@link Card#childEntered(ColumnId)}); a regra junta dois cartões, e por
 * isso fica fora deles.
 */
public final class CardNesting {

  private CardNesting() {
  }

  /**
   * Põe {@code card} sob {@code parent}; {@code current} é o pai de agora,
   * quando há. O mesmo pai não muda nada. Quem chama confere antes que o pai
   * não descende do cartão ({@link #refuseParentCycle(Card, Card)}).
   */
  public static Change<Card> nestUnder(Card card, Card parent,
      Optional<Card> current, Authorship by) {
    if (parent.id().equals(card.id())) {
      throw BoardError.invalidInput("Um cartão não pode ser pai de si mesmo");
    }
    if (!parent.board().equals(card.board())) {
      throw BoardError
          .invalidInput("O pai precisa ser um cartão do mesmo quadro");
    }
    if (parent.isArchived()) {
      throw BoardError.conflict(Card.THE_CARD + parent.title()
          + " está arquivado e não pode ser pai de outro cartão.");
    }
    if (card.parent().equals(Optional.of(parent.id()))) {
      return Change.none(card);
    }
    return Change.of(card.withParent(Optional.of(parent.id())),
        new CardParentChanged(by.occurrence(card.id().value()),
            currentRef(card, current), CardRef.of(parent)));
  }

  /** Solta {@code card} do pai; {@code current} é o pai, quando ainda existe. */
  public static Change<Card> unnest(Card card, Optional<Card> current,
      Authorship by) {
    if (card.parent().isEmpty()) {
      return Change.none(card);
    }
    return Change.of(card.withParent(Optional.empty()),
        new CardParentChanged(by.occurrence(card.id().value()),
            currentRef(card, current), null));
  }

  /** A recusa do pai que descende de {@code card} e fecharia um ciclo. */
  public static BoardError refuseParentCycle(Card card, Card descendant) {
    return BoardError.conflict(Card.THE_CARD + descendant.title()
        + " descende de " + card.title() + ": o pai fecharia um ciclo.");
  }

  /** O pai de agora no fato; sem o cartão dele, só o id, quando há. */
  private static CardRef currentRef(Card card, Optional<Card> current) {
    if (current.isPresent()) {
      return CardRef.of(current.get());
    }
    return card.parent().map(id -> new CardRef(id.value(), null)).orElse(null);
  }
}
