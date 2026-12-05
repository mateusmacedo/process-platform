package dev.playground.board.core.domain.model;

import dev.playground.board.core.domain.model.CardFact.WipLimitExceeded;
import java.util.List;
import java.util.Objects;

/**
 * O movimento de um cartão: o cartão no lugar novo com os fatos, as colunas que
 * mudaram e os vizinhos reposicionados, gravados juntos (ADR 0037).
 *
 * <p>
 * NOTE: a coluna travada recusa o cartão que sai, que entra ou que muda de
 * lugar nela. Noutra coluna, o limite rígido cheio recusa com
 * {@code column_wip_limit}, e o flexível aceita, com o fato do limite
 * excedido. Na mesma coluna, a ocupação não muda, e a coluna só é gravada
 * quando o fim dela avança.
 */
public record CardMove(Change<Card> card, List<Column> columns,
    List<Card> shifted) {

  public CardMove {
    Objects.requireNonNull(card, "card");
    columns = List.copyOf(columns);
    shifted = List.copyOf(shifted);
  }

  /** O cartão que já está no lugar pedido: nada muda nem é gravado. */
  public static CardMove unmoved(Card card) {
    return new CardMove(Change.none(card), List.of(), List.of());
  }

  public static CardMove of(Card card, Column source, Slot slot,
      Authorship by) {
    source.requireUnlocked();
    Column target = slot.column();
    Change<Card> moved = card.moveTo(target.id(), slot.position(), by);
    if (card.isIn(target.id())) {
      List<Column> changed = target.equals(source)
          ? List.of()
          : List.of(target);
      return new CardMove(moved, changed, slot.shifted());
    }
    Column.Admission admission = target.admit();
    Column admitted = admission.column();
    Change<Card> counted = moved;
    if (admission.overLimit()) {
      WipLimitExceeded exceeded = new WipLimitExceeded(
          by.occurrence(card.id().value()), target.id().value(),
          admitted.occupancy(), admitted.wip().orElseThrow().max());
      counted = moved.andThen(state -> Change.of(state, exceeded));
    }
    return new CardMove(counted, List.of(source.release(), admitted),
        slot.shifted());
  }

  public boolean isEmpty() {
    return card.isEmpty();
  }
}
