package dev.playground.board.core.domain.model;

import dev.playground.board.core.domain.model.LegacyFact.CardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyStored;
import java.util.Optional;

/**
 * Os campos de transição do motor de processos do painel no cartão, que ele
 * guarda sem ler e a cópia não leva.
 */
public final class CardLegacy {

  private CardLegacy() {
  }

  /** Guarda o valor do campo; o mesmo valor fica como está, sem fato. */
  public static Change<Card> storeLegacy(Card card, LegacyValue value,
      Authorship by) {
    requireCardField(value.field());
    Optional<String> current = card.legacy().value(value.field());
    if (current.isPresent() && current.get().equals(value.json())) {
      return Change.none(card);
    }
    return Change.of(card.withLegacy(card.legacy().with(value)),
        new CardLegacyStored(by.occurrence(card.id().value()),
            value.field().jsonName()));
  }

  /** Tira o campo do cartão; sem ele, fica como está. */
  public static Change<Card> clearLegacy(Card card, LegacyField field,
      Authorship by) {
    requireCardField(field);
    if (card.legacy().value(field).isEmpty()) {
      return Change.none(card);
    }
    return Change.of(card.withLegacy(card.legacy().without(field)),
        new CardLegacyCleared(by.occurrence(card.id().value()),
            field.jsonName()));
  }

  private static void requireCardField(LegacyField field) {
    if (field.owner() != LegacyField.Owner.CARD) {
      throw new IllegalArgumentException(
          "o campo de transição não é do cartão: " + field.jsonName());
    }
  }
}
