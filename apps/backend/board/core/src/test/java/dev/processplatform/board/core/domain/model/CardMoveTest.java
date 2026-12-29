package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardFact.CardMoved;
import dev.processplatform.board.core.domain.model.CardFact.WipLimitExceeded;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CardMoveTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final ColumnId TODO = new ColumnId("c-todo");
  private static final ColumnId DOING = new ColumnId("c-doing");
  private static final Revision SAVED = new Revision(1);
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final Occurrence AT_CARD = new Occurrence("w-1", "card-1",
      "p-ana", "2026-12-05T12:00:00Z");

  private static Column column(ColumnId id, Optional<WipLimit> wip,
      boolean locked, int occupancy) {
    return new Column(id, BOARD, "Coluna " + id.value(), Position.first(), wip,
        false, locked, occupancy, Optional.of(Position.first()), SAVED);
  }

  private static Card card() {
    return new Card(new CardId("card-1"), BOARD, TODO, 1, Position.first(),
        "Comprar", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0,
        SAVED);
  }

  @Test
  void releasesTheSourceAndAdmitsTheTarget() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Slot slot = Slot.atEnd(column(DOING, Optional.empty(), false, 0));

    CardMove move = CardMove.of(card(), todo, slot, BY);

    assertEquals(DOING, move.card().state().column());
    assertEquals(slot.position(), move.card().state().position());
    assertEquals(List.of(new CardMoved(AT_CARD, "c-todo", "c-doing",
        slot.position().value())), move.card().facts());
    assertEquals(0, move.columns().get(0).occupancy());
    assertEquals(TODO, move.columns().get(0).id());
    assertEquals(1, move.columns().get(1).occupancy());
    assertEquals(slot.column().cardsEnd(), move.columns().get(1).cardsEnd());
    assertEquals(List.of(), move.shifted());
  }

  @Test
  void admitsOverTheSoftLimitWithTheFact() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Slot slot = Slot.atEnd(
        column(DOING, Optional.of(new WipLimit(2, false)), false, 2));

    CardMove move = CardMove.of(card(), todo, slot, BY);

    assertEquals(3, move.columns().get(1).occupancy());
    assertEquals(new WipLimitExceeded(AT_CARD, "c-doing", 3, 2),
        move.card().facts().get(1));
  }

  @Test
  void refusesTheFullStrictLimit() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Slot slot = Slot.atEnd(
        column(DOING, Optional.of(new WipLimit(2, true)), false, 2));

    Card card = card();
    BoardError error = assertThrows(BoardError.class,
        () -> CardMove.of(card, todo, slot, BY));

    assertEquals(Code.COLUMN_WIP_LIMIT, error.code());
  }

  @Test
  void turnsASourceColumnThatReadsEmptyIntoARetryableConflict() {
    Column todo = column(TODO, Optional.empty(), false, 0);
    Slot slot = Slot.atEnd(column(DOING, Optional.empty(), false, 0));

    Card card = card();
    BoardError error = assertThrows(BoardError.class,
        () -> CardMove.of(card, todo, slot, BY));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void refusesToLeaveALockedColumn() {
    Column todo = column(TODO, Optional.empty(), true, 1);
    Slot slot = Slot.atEnd(column(DOING, Optional.empty(), false, 0));

    Card card = card();
    BoardError error = assertThrows(BoardError.class,
        () -> CardMove.of(card, todo, slot, BY));

    assertEquals(Code.COLUMN_LOCKED, error.code());
  }

  @Test
  void refusesToEnterALockedColumn() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Slot slot = Slot.atEnd(column(DOING, Optional.empty(), true, 0));

    Card card = card();
    BoardError error = assertThrows(BoardError.class,
        () -> CardMove.of(card, todo, slot, BY));

    assertEquals(Code.COLUMN_LOCKED, error.code());
  }

  @Test
  void refusesToChangePlaceInsideALockedColumn() {
    Column todo = column(TODO, Optional.empty(), true, 2);
    Slot slot = new Slot(todo, Position.after(Position.first()).orElseThrow(),
        List.of());

    Card card = card();
    BoardError error = assertThrows(BoardError.class,
        () -> CardMove.of(card, todo, slot, BY));

    assertEquals(Code.COLUMN_LOCKED, error.code());
  }

  @Test
  void keepsTheColumnWhenChangingPlaceInsideIt() {
    Column todo = column(TODO, Optional.of(new WipLimit(2, true)), false, 2);
    Position later = Position.after(Position.first()).orElseThrow();

    CardMove move = CardMove.of(card(), todo, new Slot(todo, later, List.of()),
        BY);

    assertEquals(later, move.card().state().position());
    assertEquals(List.of(), move.columns());
    assertEquals(1, move.card().facts().size());
  }

  @Test
  void writesTheColumnWhenTheCardGoesToItsEnd() {
    Column todo = column(TODO, Optional.empty(), false, 2);
    Slot slot = Slot.atEnd(todo);

    CardMove move = CardMove.of(card(), todo, slot, BY);

    assertEquals(List.of(slot.column()), move.columns());
    assertEquals(2, move.columns().get(0).occupancy());
  }

  @Test
  void carriesTheShiftedNeighbors() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Card neighbor = new Card(new CardId("card-2"), BOARD, DOING, 2,
        Position.first(), "Pagar", "", Optional.empty(), CardFieldValues.none(),
        List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(),
        Optional.empty(), 0, SAVED);
    Card shifted = neighbor
        .shiftedTo(Position.after(Position.first()).orElseThrow());
    Slot slot = new Slot(column(DOING, Optional.empty(), false, 1),
        Position.first(), List.of(shifted));

    CardMove move = CardMove.of(card(), todo, slot, BY);

    assertEquals(List.of(shifted), move.shifted());
  }

  @Test
  void staysWithoutChangeWhenUnmoved() {
    Card card = card();

    CardMove move = CardMove.unmoved(card);

    assertTrue(move.isEmpty());
    assertEquals(card, move.card().state());
    assertEquals(List.of(), move.columns());
    assertEquals(List.of(), move.shifted());
  }

  private static Card parent(String id, ColumnId column, Position position) {
    return new Card(new CardId(id), BOARD, column, 9, position, "Mudança", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), Optional.empty(), List.of(),
        ChildCounts.none().entered(TODO), 0, SAVED);
  }

  @Test
  void movesTheChildInTheCountOfTheParent() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Slot slot = Slot.atEnd(column(DOING, Optional.empty(), false, 0));
    Card parent = parent("card-9", TODO, Position.first());

    CardMove move = CardMove.of(card(), todo, slot, BY).countedBy(parent,
        TODO);

    Card counted = move.parent().orElseThrow();
    assertEquals(0, counted.children().in(TODO));
    assertEquals(1, counted.children().in(DOING));
    assertEquals(SAVED, counted.revision());
  }

  @Test
  void countsInTheNeighborWhenTheParentIsShifted() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Card parent = parent("card-9", DOING, Position.first());
    Card shifted = parent
        .shiftedTo(Position.after(Position.first()).orElseThrow());
    Card other = parent("card-8", DOING, Position.first());
    Slot slot = new Slot(column(DOING, Optional.empty(), false, 2),
        Position.first(), List.of(other, shifted));

    CardMove move = CardMove.of(card(), todo, slot, BY).countedBy(parent,
        TODO);

    assertEquals(Optional.empty(), move.parent());
    assertEquals(1, move.shifted().get(1).children().in(DOING));
    assertEquals(shifted.position(), move.shifted().get(1).position());
    assertEquals(other, move.shifted().get(0));
  }

  @Test
  void leavesTheParentOutWhenTheCardStaysInTheColumn() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Slot slot = new Slot(todo, Position.after(Position.first()).orElseThrow(),
        List.of());

    CardMove move = CardMove.of(card(), todo, slot, BY);

    assertSame(move, move.countedBy(parent("card-9", TODO, Position.first()),
        TODO));
  }

  @Test
  void guardsOnlyTheCardsTheMoveDoesNotWrite() {
    Column todo = column(TODO, Optional.empty(), false, 1);
    Card parent = parent("card-9", TODO, Position.first());
    Card blocker = parent("card-7", DOING, Position.first());
    Slot slot = Slot.atEnd(column(DOING, Optional.empty(), false, 0));

    CardMove move = CardMove.of(card(), todo, slot, BY)
        .countedBy(parent, TODO).guardedBy(List.of(parent, blocker, card()));

    assertEquals(List.of(blocker), move.guards());
  }
}
