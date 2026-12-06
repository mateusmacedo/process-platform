package dev.playground.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A mudança de uma relação entre dois cartões de quadros diferentes do mesmo
 * workspace, que fica nas duas pontas: {@code card}, o cartão do pedido, e
 * {@code other}, a outra ponta. As duas são gravadas juntas, ou nenhuma, e
 * cada uma leva o próprio fato (ADR 0038).
 */
public record RelationChange(Change<Card> card, Change<Card> other) {

  public RelationChange {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(other, "other");
  }

  /** Relaciona {@code card}, do quadro {@code board}, com {@code other}. */
  public static RelationChange link(Card card, Board board, Card other,
      Board otherBoard, Authorship by) {
    return new RelationChange(card.relateTo(other, otherBoard, by),
        other.relateTo(card, board, by));
  }

  /** Desfaz a relação entre {@code card}, do quadro {@code board}, e {@code other}. */
  public static RelationChange unlink(Card card, Board board, Card other,
      Board otherBoard, Authorship by) {
    return new RelationChange(card.unrelateFrom(other, otherBoard, by),
        other.unrelateFrom(card, board, by));
  }

  /**
   * O pedido que não muda nada, decidido sem ler a outra ponta: as duas
   * mudanças vazias ficam sobre o cartão do pedido.
   */
  public static RelationChange none(Card card) {
    return new RelationChange(Change.none(card), Change.none(card));
  }

  public boolean isEmpty() {
    return card.isEmpty() && other.isEmpty();
  }

  /** Os fatos das duas pontas, os do cartão do pedido primeiro. */
  public List<DomainFact> facts() {
    List<DomainFact> all = new ArrayList<>(card.facts());
    all.addAll(other.facts());
    return all;
  }
}
