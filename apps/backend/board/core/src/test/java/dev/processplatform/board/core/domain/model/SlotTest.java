package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;

class SlotTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final int MAX_BISECTIONS = 10_000;

  static Column column(ColumnId id, Optional<Position> cardsEnd) {
    return new Column(id, BOARD, "Coluna " + id.value(), Position.first(),
        Optional.empty(), false, false, 0, cardsEnd, SAVED);
  }

  static Card card(String id, ColumnId column, Position position) {
    return new Card(new CardId(id), BOARD, column, 1, position, "Cartão " + id,
        "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), 0, SAVED);
  }

  /** As posições de baixo e de cima, sem chave livre entre elas. */
  static Position[] crowded(Position low, Position high) {
    Position top = high;
    for (int bisection = 0; bisection < MAX_BISECTIONS; bisection++) {
      Optional<Position> middle = Position.between(low, top);
      if (middle.isEmpty()) {
        return new Position[]{low, top};
      }
      top = middle.get();
    }
    throw new AssertionError("as posições não se esgotaram");
  }

  /** {@code count} posições crescentes a partir de {@code start}, inclusive. */
  static List<Position> ascending(Position start, int count) {
    List<Position> positions = new ArrayList<>();
    Position current = start;
    for (int index = 0; index < count; index++) {
      positions.add(current);
      current = Position.after(current).orElseThrow();
    }
    return positions;
  }

  @Test
  void placesTheCardAfterTheEndOfTheColumn() {
    Position end = Position.after(Position.first()).orElseThrow();
    Column todo = column(TODO, Optional.of(end));

    Slot slot = Slot.atEnd(todo);

    assertTrue(slot.position().compareTo(end) > 0);
    assertEquals(Optional.of(slot.position()), slot.column().cardsEnd());
    assertEquals(List.of(), slot.shifted());
  }

  @Test
  void placesTheCardBeforeTheFirstOne() {
    Card first = card("a", TODO, Position.first());

    Slot slot = Slot.before(column(TODO, Optional.empty()), first,
        Optional.empty()).orElseThrow();

    assertTrue(slot.position().compareTo(first.position()) < 0);
  }

  @Test
  void placesTheCardBetweenTheNeighbors() {
    List<Position> positions = ascending(Position.first(), 2);
    Card previous = card("a", TODO, positions.get(0));
    Card next = card("b", TODO, positions.get(1));
    Column todo = column(TODO, Optional.of(positions.get(1)));

    Slot slot = Slot.before(todo, next, Optional.of(previous)).orElseThrow();

    assertTrue(slot.position().compareTo(previous.position()) > 0);
    assertTrue(slot.position().compareTo(next.position()) < 0);
    assertSame(todo, slot.column());
  }

  @Test
  void findsNoPlaceBetweenCrowdedNeighbors() {
    Position[] pair = crowded(Position.first(),
        Position.after(Position.first()).orElseThrow());

    Optional<Slot> slot = Slot.before(column(TODO, Optional.empty()),
        card("b", TODO, pair[1]), Optional.of(card("a", TODO, pair[0])));

    assertTrue(slot.isEmpty());
  }

  @Test
  void spreadsTheStretchAroundTheGapInsideTheOuterCards() {
    Position start = Position.after(Position.first()).orElseThrow();
    List<Position> before = ascending(start, 12);
    Position[] pair = crowded(before.get(11),
        Position.after(before.get(11)).orElseThrow());
    List<Position> after = ascending(Position.after(pair[1]).orElseThrow(),
        10);
    List<Card> preceding = new ArrayList<>();
    for (int index = 11; index >= 0; index--) {
      preceding.add(card("p" + index, TODO, before.get(index)));
    }
    Card next = card("next", TODO, pair[1]);
    List<Card> following = new ArrayList<>();
    for (int index = 0; index < 10; index++) {
      following.add(card("f" + index, TODO, after.get(index)));
    }
    Column todo = column(TODO, Optional.of(after.get(9)));
    Card moving = card("moving", DOING, Position.first());

    Slot slot = Slot.spreading(todo, moving, next, preceding.subList(0, 12),
        following.subList(0, 10));

    List<Position> stretch = new ArrayList<>();
    for (Card shifted : slot.shifted()) {
      stretch.add(shifted.position());
    }
    assertEquals(20, slot.shifted().size());
    stretch.add(10, slot.position());
    for (int index = 1; index < stretch.size(); index++) {
      assertTrue(stretch.get(index - 1).compareTo(stretch.get(index)) < 0);
    }
    assertTrue(stretch.get(0).compareTo(before.get(1)) > 0);
    assertTrue(stretch.get(20).compareTo(after.get(9)) < 0);
    assertEquals("p11", slot.shifted().get(9).id().value());
    assertEquals("next", slot.shifted().get(10).id().value());
    assertEquals("f8", slot.shifted().get(19).id().value());
    assertSame(todo, slot.column());
  }

  @Test
  void leavesTheMovingCardOutOfTheStretchAndAdvancesTheEnd() {
    Position second = Position.after(Position.first()).orElseThrow();
    Position[] pair = crowded(second, Position.after(second).orElseThrow());
    Card previous = card("a", TODO, pair[0]);
    Card next = card("b", TODO, pair[1]);
    Card moving = card("moving", TODO,
        Position.after(pair[1]).orElseThrow());
    Column todo = column(TODO, Optional.of(next.position()));

    Slot slot = Slot.spreading(todo, moving, next, List.of(previous),
        List.of(moving));

    assertEquals(2, slot.shifted().size());
    assertTrue(slot.position().compareTo(slot.shifted().get(0).position()) > 0);
    assertTrue(slot.position().compareTo(slot.shifted().get(1).position()) < 0);
    assertEquals(Optional.of(slot.shifted().get(1).position()),
        slot.column().cardsEnd());
  }

  @Test
  void keepsTheEndWhenTheStretchStaysBelowIt() {
    Position[] pair = crowded(Position.first(),
        Position.after(Position.first()).orElseThrow());
    Card previous = card("a", TODO, pair[0]);
    Card next = card("b", TODO, pair[1]);
    Position farEnd = Position.after(Position.after(pair[1]).orElseThrow())
        .orElseThrow();
    Column todo = column(TODO, Optional.of(farEnd));

    Slot slot = Slot.spreading(todo, card("moving", DOING, Position.first()),
        next, List.of(previous), List.of());

    assertSame(todo, slot.column());
  }

  @Test
  void refusesWhenNotEvenTheStretchHasRoom() {
    Position[] outer = crowded(Position.first(),
        Position.after(Position.first()).orElseThrow());
    List<Card> preceding = new ArrayList<>();
    for (int index = 0; index < 11; index++) {
      preceding.add(card("p" + index, TODO, outer[0]));
    }
    List<Card> following = new ArrayList<>();
    for (int index = 0; index < 10; index++) {
      following.add(card("f" + index, TODO, outer[1]));
    }
    Card next = card("next", TODO, outer[1]);
    Column todo = column(TODO, Optional.of(outer[1]));
    Card moving = card("moving", DOING, Position.first());

    BoardError error = assertThrows(BoardError.class,
        () -> Slot.spreading(todo, moving, next, preceding, following));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void extendsTheEndOnlyBeyondTheRecordedOne() {
    Position end = Position.after(Position.first()).orElseThrow();
    Column todo = column(TODO, Optional.of(end));

    assertSame(todo, todo.extendEndTo(Position.first()));
    assertSame(todo, todo.extendEndTo(end));
    Position further = Position.after(end).orElseThrow();
    assertEquals(Optional.of(further),
        todo.extendEndTo(further).cardsEnd());
    assertEquals(Optional.of(end),
        column(TODO, Optional.empty()).extendEndTo(end).cardsEnd());
  }
}
