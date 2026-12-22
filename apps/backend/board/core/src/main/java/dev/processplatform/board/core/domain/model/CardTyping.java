package dev.processplatform.board.core.domain.model;

import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardTypeChanged;
import dev.processplatform.board.core.domain.model.CardFact.CardTypeCleared;

/**
 * O tipo do cartão e os valores dos campos dele, já conferidos contra os
 * campos do tipo; o cartão sem tipo, o tipo padrão, não tem valores.
 */
public final class CardTyping {

  private CardTyping() {
  }

  /** Põe {@code card} no tipo; o mesmo tipo só troca os valores. */
  public static Change<Card> retype(Card card, CardTypeId newType,
      CardFieldValues values, Authorship by) {
    if (card.type().equals(Optional.of(newType))) {
      return fill(card, values, by);
    }
    return Change.of(card.withType(Optional.of(newType), values),
        new CardTypeChanged(by.occurrence(card.id().value()),
            newType.value()));
  }

  /** Volta {@code card} ao tipo padrão, sem tipo do catálogo e sem valores. */
  public static Change<Card> clearType(Card card, Authorship by) {
    if (card.type().isEmpty()) {
      return Change.none(card);
    }
    return Change.of(card.withType(Optional.empty(), CardFieldValues.none()),
        new CardTypeCleared(by.occurrence(card.id().value())));
  }

  /** Troca os valores dos campos de {@code card}. */
  public static Change<Card> fill(Card card, CardFieldValues values,
      Authorship by) {
    List<String> changed = values.changedFrom(card.fields());
    if (changed.isEmpty()) {
      return Change.none(card);
    }
    return Change.of(card.withType(card.type(), values),
        new CardFieldsChanged(by.occurrence(card.id().value()), changed));
  }
}
