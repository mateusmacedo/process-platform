package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.BlockerAdded;
import dev.processplatform.board.core.domain.model.CardFact.BlockerRemoved;
import dev.processplatform.board.core.domain.model.CardFact.CardRef;

/**
 * Os bloqueadores de um cartão: cartões do mesmo quadro que o seguram, na
 * ordem em que entraram; a regra junta dois cartões, e por isso fica fora
 * deles.
 */
public final class CardBlocking {

  public static final int BLOCKERS_MAX = 20;

  private CardBlocking() {
  }

  /**
   * Faz {@code blocker}, do mesmo quadro, bloquear {@code card}; o que já
   * bloqueia não muda nada. Quem chama confere antes que o bloqueador não
   * depende do cartão ({@link #refuseBlockerCycle(Card, Card)}).
   */
  public static Change<Card> addBlocker(Card card, Card blocker,
      Authorship by) {
    if (blocker.id().equals(card.id())) {
      throw BoardError
          .invalidInput("Um cartão não pode bloquear a si mesmo");
    }
    if (!blocker.board().equals(card.board())) {
      throw BoardError
          .invalidInput("O bloqueador precisa ser um cartão do mesmo quadro");
    }
    if (blocker.isArchived()) {
      throw BoardError.conflict(Card.THE_CARD + blocker.title()
          + " está arquivado e não pode bloquear outro cartão.");
    }
    if (card.blockers().contains(blocker.id())) {
      return Change.none(card);
    }
    if (card.blockers().size() >= BLOCKERS_MAX) {
      throw BoardError.conflict(
          "O cartão tem no máximo " + BLOCKERS_MAX + " bloqueadores.");
    }
    List<CardId> grown = new ArrayList<>(card.blockers());
    grown.add(blocker.id());
    return Change.of(card.withBlockers(grown), new BlockerAdded(
        by.occurrence(card.id().value()), CardRef.of(blocker)));
  }

  /**
   * Tira o bloqueador de {@code card}; {@code blocker} é o cartão dele, quando
   * ainda existe. O que não bloqueia não muda nada.
   */
  public static Change<Card> removeBlocker(Card card, CardId blockerId,
      Optional<Card> blocker, Authorship by) {
    if (!card.blockers().contains(blockerId)) {
      return Change.none(card);
    }
    List<CardId> kept = new ArrayList<>(card.blockers());
    kept.remove(blockerId);
    CardRef removed = blocker.map(CardRef::of)
        .orElse(new CardRef(blockerId.value(), null));
    return Change.of(card.withBlockers(kept),
        new BlockerRemoved(by.occurrence(card.id().value()), removed));
  }

  /**
   * A recusa do bloqueador que já depende de {@code card} e fecharia um ciclo.
   */
  public static BoardError refuseBlockerCycle(Card card, Card blocker) {
    return BoardError.conflict(Card.THE_CARD + blocker.title()
        + " já depende de " + card.title()
        + ": a dependência fecharia um ciclo.");
  }
}
