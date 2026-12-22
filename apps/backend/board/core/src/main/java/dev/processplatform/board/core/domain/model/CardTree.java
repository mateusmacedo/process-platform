package dev.processplatform.board.core.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

import dev.processplatform.board.core.BoardError;

/**
 * O cartão com os descendentes que um comando leva junto: arquivar, restaurar
 * e copiar. Os cartões vêm em ordem, cada um seguido dos filhos dele, na ordem
 * das colunas do quadro e das posições, como o painel mostra.
 *
 * <p>
 * NOTE: a árvore inteira é gravada numa transação só, que tem até 100 ações
 * (ADR 0037); por isso cada comando leva até o número de cartões do
 * {@link Reach} dele, contando com o cartão escolhido.
 */
public record CardTree(List<Card> cards) {

  /** Até quantos cartões cada comando leva numa transação. */
  public enum Reach {

    ARCHIVE(20, "arquivar"),
    RESTORE(20, "restaurar"),
    COPY(10, "copiar");

    private final int max;
    private final String verb;

    Reach(int max, String verb) {
      this.max = max;
      this.verb = verb;
    }

    public int max() {
      return max;
    }

    /**
     * Recusa com {@code conflict} a árvore de {@code root} que passa de
     * {@link #max()} cartões, contando com ele.
     */
    public void requireWithin(Card root, int count) {
      if (count > max) {
        throw BoardError.conflict("O cartão " + root.title()
            + " tem descendentes demais para " + verb + " de uma vez: são no"
            + " máximo " + max + " cartões, contando com ele.");
      }
    }
  }

  public CardTree {
    cards = List.copyOf(cards);
    if (cards.isEmpty()) {
      throw new IllegalArgumentException("a árvore tem ao menos a raiz");
    }
  }

  /**
   * A árvore de {@code root} com os filhos que {@code childrenOf} dá a cada
   * cartão; o cartão que já apareceu não entra de novo, então um ciclo
   * gravado não repete ninguém.
   */
  public static CardTree of(Card root, Map<CardId, List<Card>> childrenOf,
      BoardColumns columns) {
    Comparator<Card> screenOrder = screenOrder(columns);
    List<Card> ordered = new ArrayList<>();
    Set<CardId> seen = new HashSet<>();
    Deque<Card> pending = new ArrayDeque<>();
    pending.push(root);
    seen.add(root.id());
    while (!pending.isEmpty()) {
      Card card = pending.pop();
      ordered.add(card);
      List<Card> children = new ArrayList<>();
      for (Card child : childrenOf.getOrDefault(card.id(), List.of())) {
        if (seen.add(child.id())) {
          children.add(child);
        }
      }
      children.sort(screenOrder.reversed());
      for (Card child : children) {
        pending.push(child);
      }
    }
    return new CardTree(ordered);
  }

  public Card root() {
    return cards.get(0);
  }

  /**
   * Tira das colunas o cartão e os descendentes, que guardam a coluna de onde
   * saíram; cada coluna perde os dela, e a travada recusa. {@code parent} é o
   * pai da raiz, que deixa de contá-la entre os filhos; os filhos dos
   * descendentes continuam contados neles, porque saem e voltam juntos.
   */
  public CardTreeShift archive(BoardColumns columns, Optional<Card> parent,
      Authorship by) {
    Card root = root();
    Map<ColumnId, Column> touched = new LinkedHashMap<>();
    List<Change<Card>> archived = new ArrayList<>();
    for (Card card : cards) {
      Column column = touched.containsKey(card.column())
          ? touched.get(card.column())
          : columns.require(card.column());
      touched.put(card.column(), column.release());
      archived.add(CardArchiving.archiveWith(card, root, by));
    }
    Optional<Card> counted = parent
        .map(found -> found.childLeft(root.column()));
    return new CardTreeShift(archived, List.copyOf(touched.values()), counted,
        Optional.empty());
  }

  /**
   * Devolve a árvore arquivada ao fim da coluna de onde cada cartão saiu, ou
   * da primeira, se ela sumiu; a travada e a de limite rígido cheia recusam.
   * O pai da raiz nas colunas volta a contá-la; arquivado ou sumido, solta.
   */
  public CardTreeShift restore(Board board, BoardColumns columns,
      Optional<Card> parent, Authorship by) {
    Card root = root();
    CardArchiving.requireRestorable(root);
    Column fallback = firstColumn(columns, root);
    Map<ColumnId, Column> touched = new LinkedHashMap<>();
    Map<CardId, Change<Card>> restored = new LinkedHashMap<>();
    for (Card card : cards) {
      ColumnId target = columns.find(card.column()).map(Column::id)
          .orElse(fallback.id());
      Column column = touched.containsKey(target)
          ? touched.get(target)
          : columns.require(target);
      Slot slot = Slot.atEnd(column);
      touched.put(target, slot.column().admit().column());
      restored.put(card.id(),
          CardArchiving.restoreWith(card, root, target, slot.position(),
              board.labels(), by));
      movedInParent(restored, card, target);
    }
    return withRootParent(restored, List.copyOf(touched.values()), parent,
        by);
  }

  /**
   * Copia a árvore com a mesma hierarquia, cada cópia logo abaixo do original
   * ({@code following}) ou no fim da coluna, e a da raiz sob o pai dele; os
   * números saem do quadro na ordem da árvore, e a coluna travada e a de
   * limite rígido cheia recusam. {@code ids} são os ids das cópias.
   */
  public CardTreeCopy copy(Board board, BoardColumns columns,
      Optional<Card> parent, Map<CardId, Card> following, List<CardId> ids,
      Authorship by) {
    if (ids.size() != cards.size()) {
      throw new IllegalArgumentException(
          "uma cópia por cartão da árvore: " + ids.size());
    }
    Card root = root();
    Map<CardId, CardId> copyIds = new HashMap<>();
    for (int index = 0; index < cards.size(); index++) {
      copyIds.put(cards.get(index).id(), ids.get(index));
    }
    Board numbered = board;
    Map<ColumnId, Column> touched = new LinkedHashMap<>();
    Map<CardId, Change<Card>> copies = new LinkedHashMap<>();
    Map<CardTypeId, Integer> typeUses = new LinkedHashMap<>();
    CardCopying copying = new CardCopying(board.labels(), board.codePrefix(),
        by);
    for (Card original : cards) {
      Board.NumberedCard next = numbered.numberNextCard();
      numbered = next.board();
      Column column = touched.containsKey(original.column())
          ? touched.get(original.column())
          : columns.require(original.column());
      Slot slot = below(original, following.get(original.id()), column);
      touched.put(original.column(), slot.column().admit().column());
      boolean isRoot = original.id().equals(root.id());
      Optional<CardId> copyParent = isRoot
          ? original.parent()
          : original.parent().map(copyIds::get);
      copies.put(original.id(),
          copying.copy(original, copyIds.get(original.id()), next.number(),
              slot.position(), copyParent, isRoot));
      if (!isRoot) {
        enteredInParentCopy(copies, original);
      }
      original.type().ifPresent(type -> typeUses.merge(type, 1, Integer::sum));
    }
    Optional<Card> counted = parent
        .map(found -> found.childEntered(root.column()));
    return new CardTreeCopy(numbered, board.nextNumber(),
        List.copyOf(copies.values()), List.copyOf(touched.values()), counted,
        typeUses);
  }

  /**
   * O filho que voltou a outra coluna, porque a dele sumiu, muda de coluna
   * na contagem do pai restaurado junto.
   */
  private static void movedInParent(Map<CardId, Change<Card>> restored,
      Card card, ColumnId target) {
    boolean sameColumn = card.column().equals(target);
    if (sameColumn || !hasParentIn(restored, card)) {
      return;
    }
    replaceState(restored, card.parent().get(),
        parent -> parent.childMoved(card.column(), target));
  }

  /** A cópia do filho entra na contagem da cópia do pai. */
  private static void enteredInParentCopy(Map<CardId, Change<Card>> copies,
      Card original) {
    if (!hasParentIn(copies, original)) {
      return;
    }
    replaceState(copies, original.parent().get(),
        parent -> parent.childEntered(original.column()));
  }

  private static boolean hasParentIn(Map<CardId, Change<Card>> written,
      Card card) {
    return card.parent().isPresent()
        && written.containsKey(card.parent().get());
  }

  private static void replaceState(Map<CardId, Change<Card>> written,
      CardId id, UnaryOperator<Card> recount) {
    Change<Card> change = written.get(id);
    written.put(id, new Change<>(recount.apply(change.state()),
        change.facts()));
  }

  private CardTreeShift withRootParent(Map<CardId, Change<Card>> restored,
      List<Column> columns, Optional<Card> parent, Authorship by) {
    Card root = root();
    Change<Card> rootChange = restored.get(root.id());
    if (root.parent().isEmpty()) {
      return new CardTreeShift(List.copyOf(restored.values()), columns,
          Optional.empty(), Optional.empty());
    }
    boolean parentLive = parent.isPresent() && !parent.get().isArchived();
    if (parentLive) {
      Card counted = parent.get().childEntered(rootChange.state().column());
      return new CardTreeShift(List.copyOf(restored.values()), columns,
          Optional.of(counted), Optional.empty());
    }
    restored.put(root.id(),
        rootChange.andThen(card -> CardNesting.unnest(card, parent, by)));
    return new CardTreeShift(List.copyOf(restored.values()), columns,
        Optional.empty(), root.parent());
  }

  private static Slot below(Card original, Card next, Column column) {
    if (next == null) {
      return Slot.atEnd(column);
    }
    Optional<Position> between = Position.between(original.position(),
        next.position());
    if (between.isEmpty()) {
      return Slot.atEnd(column);
    }
    return new Slot(column, between.get(), List.of());
  }

  private static Column firstColumn(BoardColumns columns, Card root) {
    if (columns.ordered().isEmpty()) {
      throw BoardError.conflict("O quadro não tem coluna para receber o"
          + " cartão " + root.title() + ".");
    }
    return columns.ordered().get(0);
  }

  private static Comparator<Card> screenOrder(BoardColumns columns) {
    Map<ColumnId, Integer> order = new HashMap<>();
    for (Column column : columns.ordered()) {
      order.put(column.id(), order.size());
    }
    return Comparator
        .comparingInt(
            (Card card) -> order.getOrDefault(card.column(), Integer.MAX_VALUE))
        .thenComparing(Card::position)
        .thenComparing(card -> card.id().value());
  }
}
