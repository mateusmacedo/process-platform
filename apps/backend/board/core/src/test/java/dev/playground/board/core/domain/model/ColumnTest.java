package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ColumnTest {

  private static final BoardId BOARD = new BoardId("b-1");

  private static Column doing() {
    return Column.create(new ColumnId("c-doing"), BOARD, " Em andamento ",
        Position.first());
  }

  private static Column withCards(Column column, int cards) {
    Column filled = column;
    for (int added = 0; added < cards; added++) {
      filled = filled.admit().column();
    }
    return filled;
  }

  @Test
  void startsEmptyVisibleUnlockedAndWithoutLimit() {
    Column column = doing();

    assertEquals("Em andamento", column.name());
    assertEquals(0, column.occupancy());
    assertEquals(Optional.empty(), column.wip());
    assertFalse(column.hidden());
    assertFalse(column.locked());
    assertEquals(Revision.unsaved(), column.revision());
  }

  @Test
  void changesNamePositionAndVisibility() {
    Position later = Position.after(Position.first()).orElseThrow();
    Column changed = doing().renamed("Fazendo").movedTo(later)
        .withHidden(true).withLocked(true);

    assertEquals("Fazendo", changed.name());
    assertEquals(later, changed.position());
    assertTrue(changed.hidden());
    assertTrue(changed.locked());
    assertThrows(BoardError.class, () -> doing().renamed(""));
  }

  @Test
  void admitsCardsWithoutLimit() {
    Column.Admission admission = withCards(doing(), 5).admit();

    assertEquals(6, admission.column().occupancy());
    assertFalse(admission.overLimit());
  }

  @Test
  void refusesTheCardThatPassesAStrictLimit() {
    Column full = withCards(
        doing().withWip(Optional.of(new WipLimit(3, true))), 3);

    BoardError error = assertThrows(BoardError.class, full::admit);

    assertEquals(Code.COLUMN_WIP_LIMIT, error.code());
    assertEquals(Map.of("columnId", "c-doing", "occupancy", 3, "limit", 3),
        error.details());
  }

  @Test
  void admitsAndWarnsWhenAFlexibleLimitIsPassed() {
    Column full = withCards(
        doing().withWip(Optional.of(new WipLimit(2, false))), 2);

    Column.Admission admission = full.admit();

    assertEquals(3, admission.column().occupancy());
    assertTrue(admission.overLimit());
  }

  @Test
  void releasesACardThatLeft() {
    Column column = withCards(doing(), 2);

    assertEquals(1, column.release().occupancy());
    assertThrows(IllegalStateException.class, () -> doing().release());
  }

  @Test
  void lockedColumnRefusesCardsComingInOrGoingOut() {
    Column locked = withCards(doing(), 1).withLocked(true);

    assertEquals(Code.COLUMN_LOCKED,
        assertThrows(BoardError.class, locked::admit).code());
    assertEquals(Code.COLUMN_LOCKED,
        assertThrows(BoardError.class, locked::release).code());
    assertEquals(Code.COLUMN_LOCKED,
        assertThrows(BoardError.class, locked::requireUnlocked).code());
    doing().requireUnlocked();
  }

  @Test
  void refusesALimitBelowTheCardsItAlreadyHas() {
    Column column = withCards(doing(), 3);

    BoardError error = assertThrows(BoardError.class,
        () -> column.withWip(Optional.of(new WipLimit(2, true))));

    assertEquals(Code.COLUMN_WIP_BELOW_OCCUPANCY, error.code());
    assertEquals(Optional.of(new WipLimit(3, true)),
        column.withWip(Optional.of(new WipLimit(3, true))).wip());
    assertEquals(Optional.empty(), column.withWip(Optional.empty()).wip());
  }

  @Test
  void refusesToBeRemovedWhileItHasCards() {
    doing().requireRemovable();

    BoardError error = assertThrows(BoardError.class,
        () -> withCards(doing(), 1).requireRemovable());

    assertEquals(Code.COLUMN_HAS_CARDS, error.code());
  }

  @Test
  void rejectsOccupancyBelowZero() {
    ColumnId id = new ColumnId("c-1");

    assertThrows(IllegalArgumentException.class,
        () -> new Column(id, BOARD, "A fazer", Position.first(),
            Optional.empty(), false, false, -1, Optional.empty(),
            Revision.unsaved()));
  }

  @Test
  void refusesANameLongerThanTheLimit() {
    String tooLong = "x".repeat(Column.NAME_MAX_LENGTH + 1);

    BoardError error = assertThrows(BoardError.class, () -> Column
        .create(new ColumnId("c-1"), BOARD, tooLong, Position.first()));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void appendsTheFirstCardAtTheFirstPosition() {
    Column.Appended appended = doing().append();

    assertEquals(Position.first(), appended.position());
    assertEquals(Optional.of(Position.first()), appended.column().cardsEnd());
    assertEquals(0, appended.column().occupancy());
  }

  @Test
  void appendsAfterTheEndEvenWhenTheLastCardLeft() {
    Column.Appended first = doing().append();
    Column emptied = first.column().admit().column().release();

    Column.Appended second = emptied.append();

    assertTrue(second.position().compareTo(first.position()) > 0);
    assertEquals(Optional.of(second.position()), second.column().cardsEnd());
  }

  @Test
  void refusesToAppendWhenTheEndHasNoRoomLeft() {
    Position last = new Position("z".repeat(Position.MAX_LENGTH));
    Column full = new Column(new ColumnId("c-1"), BOARD, "A fazer",
        Position.first(), Optional.empty(), false, false, 0,
        Optional.of(last), Revision.unsaved());

    BoardError error = assertThrows(BoardError.class, full::append);

    assertEquals(Code.CONFLICT, error.code());
  }
}
