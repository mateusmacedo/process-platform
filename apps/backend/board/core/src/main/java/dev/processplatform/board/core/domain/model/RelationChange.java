package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardFact.RelationAdded;
import dev.processplatform.board.core.domain.model.CardFact.RelationRef;
import dev.processplatform.board.core.domain.model.CardFact.RelationRemoved;

/**
 * A mudança de uma relação entre dois cartões de quadros diferentes do mesmo
 * workspace, que fica nas duas pontas: {@code card}, o cartão do pedido, e
 * {@code other}, a outra ponta. As duas são gravadas juntas, ou nenhuma, e
 * cada uma leva o próprio fato (ADR 0038).
 */
public record RelationChange(Change<Card> card, Change<Card> other) {

  public static final int RELATIONS_MAX = 50;

  public RelationChange {
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(other, "other");
  }

  /** Relaciona {@code card}, do quadro {@code board}, com {@code other}. */
  public static RelationChange link(Card card, Board board, Card other,
      Board otherBoard, Authorship by) {
    return new RelationChange(relateTo(card, other, otherBoard, by),
        relateTo(other, card, board, by));
  }

  /**
   * Desfaz a relação entre {@code card}, do quadro {@code board}, e
   * {@code other}.
   */
  public static RelationChange unlink(Card card, Board board, Card other,
      Board otherBoard, Authorship by) {
    return new RelationChange(unrelateFrom(card, other, otherBoard, by),
        unrelateFrom(other, card, board, by));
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

  /**
   * Relaciona {@code card} com {@code other}, de outro quadro do workspace,
   * que está em {@code otherBoard}, no fim das relações dele; o que já está
   * relacionado não muda nada. Os dois precisam estar nas colunas, e cada um
   * tem até {@value #RELATIONS_MAX} relações.
   */
  static Change<Card> relateTo(Card card, Card other, Board otherBoard,
      Authorship by) {
    card.requireLive();
    if (other.id().equals(card.id())) {
      throw BoardError
          .invalidInput("Um cartão não pode se relacionar consigo mesmo");
    }
    if (other.board().equals(card.board())) {
      throw BoardError
          .invalidInput("O cartão relacionado precisa ser de outro quadro");
    }
    if (other.isArchived()) {
      throw BoardError.conflict(Card.THE_CARD + other.title()
          + " está arquivado e não pode ser relacionado.");
    }
    if (card.relations().contains(other.id())) {
      return Change.none(card);
    }
    if (card.relations().size() >= RELATIONS_MAX) {
      throw BoardError.conflict(Card.THE_CARD + card.title()
          + " tem no máximo " + RELATIONS_MAX + " relações.");
    }
    List<CardId> grown = new ArrayList<>(card.relations());
    grown.add(other.id());
    return Change.of(card.withRelations(grown), new RelationAdded(
        by.occurrence(card.id().value()), RelationRef.of(other, otherBoard)));
  }

  /**
   * Desfaz a relação de {@code card} com {@code other}, que está em
   * {@code otherBoard}; a que não existe não muda nada. Vale também quando a
   * outra ponta está arquivada, que perde a relação junto.
   */
  static Change<Card> unrelateFrom(Card card, Card other, Board otherBoard,
      Authorship by) {
    if (!card.relations().contains(other.id())) {
      return Change.none(card);
    }
    List<CardId> kept = new ArrayList<>(card.relations());
    kept.remove(other.id());
    return Change.of(card.withRelations(kept), new RelationRemoved(
        by.occurrence(card.id().value()), RelationRef.of(other, otherBoard)));
  }
}
