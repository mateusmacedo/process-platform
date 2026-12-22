package dev.processplatform.board.core.domain.model;

import java.time.LocalDate;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.CardDueChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardDueCleared;
import dev.processplatform.board.core.domain.model.CardFact.CardDueCompleted;
import dev.processplatform.board.core.domain.model.CardFact.CardDueReopened;

/** O prazo do cartão e a marca de prazo cumprido. */
public final class CardScheduling {

  private CardScheduling() {
  }

  /**
   * Põe o prazo de {@code card} na data; trocar a data mantém a marca de
   * prazo cumprido, como no painel.
   */
  public static Change<Card> scheduleDue(Card card, LocalDate date,
      Authorship by) {
    Optional<CardDue> due = card.due();
    if (due.isPresent() && due.get().date().equals(date)) {
      return Change.none(card);
    }
    boolean done = due.isPresent() && due.get().done();
    return Change.of(card.withDue(Optional.of(new CardDue(date, done))),
        new CardDueChanged(by.occurrence(card.id().value()), date.toString()));
  }

  /** Tira o prazo e a marca de prazo cumprido. */
  public static Change<Card> clearDue(Card card, Authorship by) {
    if (card.due().isEmpty()) {
      return Change.none(card);
    }
    return Change.of(card.withDue(Optional.empty()),
        new CardDueCleared(by.occurrence(card.id().value())));
  }

  /** Marca o prazo como cumprido; o cartão sem prazo recusa. */
  public static Change<Card> completeDue(Card card, Authorship by) {
    CardDue due = card.due().orElseThrow(() -> BoardError
        .conflict("O cartão não tem prazo para cumprir."));
    if (due.done()) {
      return Change.none(card);
    }
    return Change.of(card.withDue(Optional.of(new CardDue(due.date(), true))),
        new CardDueCompleted(by.occurrence(card.id().value())));
  }

  /** Tira a marca de prazo cumprido; sem ela, nada muda. */
  public static Change<Card> reopenDue(Card card, Authorship by) {
    Optional<CardDue> due = card.due();
    if (due.isEmpty() || !due.get().done()) {
      return Change.none(card);
    }
    return Change.of(
        card.withDue(Optional.of(new CardDue(due.get().date(), false))),
        new CardDueReopened(by.occurrence(card.id().value())));
  }
}
