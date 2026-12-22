package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.WipLimitExceeded;

/**
 * O movimento de um cartão: o cartão no lugar novo com os fatos, as colunas que
 * mudaram e os vizinhos reposicionados, gravados juntos (ADR 0037).
 *
 * <p>
 * NOTE: a coluna travada recusa o cartão que sai, que entra ou que muda de
 * lugar nela. Noutra coluna, o limite rígido cheio recusa com
 * {@code column_wip_limit}, e o flexível aceita, com o fato do limite
 * excedido. Na mesma coluna, a ocupação não muda, e a coluna só é gravada
 * quando o fim dela avança. O pai do cartão que muda de coluna entra com a
 * contagem dos filhos por coluna ({@link #countedBy(Card, ColumnId)}), e
 * {@code guards} são cartões que a gravação só confere, sem mudar: os
 * bloqueadores que deixaram o cartão entrar na coluna de conclusão.
 */
public record CardMove(Change<Card> card, List<Column> columns,
    List<Card> shifted, Optional<Card> parent, List<Card> guards) {

  public CardMove {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(parent, "parent");
    columns = List.copyOf(columns);
    shifted = List.copyOf(shifted);
    guards = List.copyOf(guards);
  }

  public CardMove(Change<Card> card, List<Column> columns,
      List<Card> shifted) {
    this(card, columns, shifted, Optional.empty(), List.of());
  }

  /** O cartão que já está no lugar pedido: nada muda nem é gravado. */
  public static CardMove unmoved(Card card) {
    return new CardMove(Change.none(card), List.of(), List.of());
  }

  /**
   * WHY: o cartão e as colunas são lidos em momentos diferentes; se outro
   * pedido já tirou o cartão da origem, a contagem dela chega a zero. É uma
   * leitura velha, e não um erro do domínio: o conflito faz o pedido ler de
   * novo (e, com a mesma chave, devolver a resposta gravada).
   */
  private static final String STALE_SOURCE = "outro pedido mudou a coluna de origem do cartão";

  public static CardMove of(Card card, Column source, Slot slot,
      Authorship by) {
    return of(card, source, slot, by, WipAdmission.WITHIN_LIMIT);
  }

  /**
   * O movimento para o lugar do {@code slot}, com o limite da coluna de
   * destino conferido como o {@code admission} pede.
   */
  public static CardMove of(Card card, Column source, Slot slot,
      Authorship by, WipAdmission admission) {
    source.requireUnlocked();
    Column target = slot.column();
    Change<Card> moved = card.moveTo(target.id(), slot.position(), by);
    if (card.isIn(target.id())) {
      List<Column> changed = target.equals(source)
          ? List.of()
          : List.of(target);
      return new CardMove(moved, changed, slot.shifted());
    }
    if (source.occupancy() == 0) {
      throw BoardError.conflict(STALE_SOURCE);
    }
    Column.Admission entry = admission == WipAdmission.BEYOND_LIMIT
        ? target.admitBeyondLimit()
        : target.admit();
    Column admitted = entry.column();
    Change<Card> counted = moved;
    if (entry.overLimit()) {
      WipLimitExceeded exceeded = new WipLimitExceeded(
          by.occurrence(card.id().value()), target.id().value(),
          admitted.occupancy(), admitted.wip().orElseThrow().max());
      counted = moved.andThen(state -> Change.of(state, exceeded));
    }
    return new CardMove(counted, List.of(source.release(), admitted),
        slot.shifted());
  }

  /**
   * O movimento com o pai do cartão, que sai da contagem da coluna de origem
   * e entra na de destino. O cartão que fica na mesma coluna não muda o pai.
   * Quando o pai é um dos vizinhos reposicionados, a contagem muda nele, para
   * o mesmo item não ser gravado duas vezes.
   */
  public CardMove countedBy(Card parentRead, ColumnId from) {
    ColumnId to = card.state().column();
    if (from.equals(to)) {
      return this;
    }
    List<Card> neighbors = new ArrayList<>();
    boolean amongNeighbors = false;
    for (Card neighbor : shifted) {
      if (neighbor.id().equals(parentRead.id())) {
        neighbors.add(neighbor.childMoved(from, to));
        amongNeighbors = true;
      } else {
        neighbors.add(neighbor);
      }
    }
    if (amongNeighbors) {
      return new CardMove(card, columns, neighbors, Optional.empty(), guards);
    }
    return new CardMove(card, columns, shifted,
        Optional.of(parentRead.childMoved(from, to)), guards);
  }

  /**
   * O movimento que confere, na mesma gravação, que os cartões lidos não
   * mudaram; os que o movimento já grava, com a condição da revisão, ficam
   * de fora.
   */
  public CardMove guardedBy(List<Card> read) {
    Set<CardId> written = new HashSet<>();
    written.add(card.state().id());
    parent.ifPresent(stored -> written.add(stored.id()));
    for (Card neighbor : shifted) {
      written.add(neighbor.id());
    }
    List<Card> kept = new ArrayList<>();
    for (Card candidate : read) {
      if (!written.contains(candidate.id())) {
        kept.add(candidate);
      }
    }
    return new CardMove(card, columns, shifted, parent, kept);
  }

  /**
   * O movimento com mais uma mudança do cartão já no lugar novo, gravada na
   * mesma transação, como a reserva da execução na coluna de gatilho.
   */
  public CardMove andThen(Function<Card, Change<Card>> next) {
    return new CardMove(card.andThen(next), columns, shifted, parent, guards);
  }

  public boolean isEmpty() {
    return card.isEmpty();
  }
}
