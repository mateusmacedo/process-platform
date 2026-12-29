package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnAdded;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnHidden;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnLocked;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRemoved;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRenamed;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRepositioned;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnShown;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnUnlocked;
import dev.processplatform.board.core.domain.model.ColumnFact.WipLimitRemoved;
import dev.processplatform.board.core.domain.model.ColumnFact.WipLimitSet;

class ColumnTest {

  private static final BoardId BOARD = new BoardId("b-1");
  private static final Authorship BY = new Authorship(new WorkspaceId("w-1"),
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-05T12:00:00Z"));
  private static final Occurrence AT_DOING = new Occurrence("w-1", "c-doing",
      "p-ana", "2026-12-05T12:00:00Z");

  private static Column doing() {
    return Column.create(new ColumnId("c-doing"), BOARD, " Em andamento ",
        Position.first(), BY).state();
  }

  private static Column limited(int max, boolean strict) {
    return doing().limitTo(new WipLimit(max, strict), BY).state();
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
    Change<Column> created = Column.create(new ColumnId("c-doing"), BOARD,
        " Em andamento ", Position.first(), BY);
    Column column = created.state();

    assertEquals("Em andamento", column.name());
    assertEquals(0, column.occupancy());
    assertEquals(Optional.empty(), column.wip());
    assertFalse(column.hidden());
    assertFalse(column.locked());
    assertEquals(Revision.unsaved(), column.revision());
    assertEquals(List.of(new ColumnAdded(AT_DOING, "b-1", "Em andamento",
        Position.first().value())), created.facts());
  }

  @Test
  void renamesWithTheFactOnlyWhenTheNameChanges() {
    Change<Column> renamed = doing().rename(" Fazendo ", BY);

    assertEquals("Fazendo", renamed.state().name());
    assertEquals(List.of(new ColumnRenamed(AT_DOING, "Fazendo")),
        renamed.facts());
    assertTrue(doing().rename("Em andamento", BY).isEmpty());
    Column doing = doing();
    assertThrows(BoardError.class, () -> doing.rename("", BY));
  }

  @Test
  void repositionsWithTheFactOnlyWhenThePositionChanges() {
    Position later = Position.after(Position.first()).orElseThrow();

    Change<Column> moved = doing().reposition(later, BY);

    assertEquals(later, moved.state().position());
    assertEquals(List.of(new ColumnRepositioned(AT_DOING, later.value())),
        moved.facts());
    assertTrue(doing().reposition(Position.first(), BY).isEmpty());
  }

  @Test
  void hidesAndShowsWithTheFacts() {
    Change<Column> hidden = doing().hide(BY);
    Change<Column> shown = hidden.state().show(BY);

    assertTrue(hidden.state().hidden());
    assertEquals(List.of(new ColumnHidden(AT_DOING)), hidden.facts());
    assertFalse(shown.state().hidden());
    assertEquals(List.of(new ColumnShown(AT_DOING)), shown.facts());
    assertTrue(hidden.state().hide(BY).isEmpty());
    assertTrue(doing().show(BY).isEmpty());
  }

  @Test
  void locksAndUnlocksWithTheFacts() {
    Change<Column> locked = doing().lock(BY);
    Change<Column> unlocked = locked.state().unlock(BY);

    assertTrue(locked.state().locked());
    assertEquals(List.of(new ColumnLocked(AT_DOING)), locked.facts());
    assertFalse(unlocked.state().locked());
    assertEquals(List.of(new ColumnUnlocked(AT_DOING)), unlocked.facts());
    assertTrue(locked.state().lock(BY).isEmpty());
    assertTrue(doing().unlock(BY).isEmpty());
  }

  @Test
  void setsAndRemovesTheLimitWithTheFacts() {
    Change<Column> set = doing().limitTo(new WipLimit(3, true), BY);
    Change<Column> removed = set.state().removeLimit(BY);

    assertEquals(Optional.of(new WipLimit(3, true)), set.state().wip());
    assertEquals(List.of(new WipLimitSet(AT_DOING, "b-1", 3, true)),
        set.facts());
    assertEquals(Optional.empty(), removed.state().wip());
    assertEquals(List.of(new WipLimitRemoved(AT_DOING, "b-1")),
        removed.facts());
  }

  @Test
  void theSameLimitOrNoLimitToRemoveChangesNothing() {
    Column column = limited(3, true);

    assertSame(column, column.limitTo(new WipLimit(3, true), BY).state());
    assertTrue(column.limitTo(new WipLimit(3, true), BY).isEmpty());
    assertTrue(doing().removeLimit(BY).isEmpty());
    assertEquals(List.of(new WipLimitSet(AT_DOING, "b-1", 3, false)),
        column.limitTo(new WipLimit(3, false), BY).facts());
  }

  @Test
  void admitsCardsWithoutLimit() {
    Column.Admission admission = withCards(doing(), 5).admit();

    assertEquals(6, admission.column().occupancy());
    assertFalse(admission.overLimit());
  }

  @Test
  void refusesTheCardThatPassesAStrictLimit() {
    Column full = withCards(limited(3, true), 3);

    BoardError error = assertThrows(BoardError.class, full::admit);

    assertEquals(Code.COLUMN_WIP_LIMIT, error.code());
    assertEquals(Map.of("columnId", "c-doing", "occupancy", 3, "limit", 3),
        error.details());
  }

  @Test
  void admitsAndWarnsWhenAFlexibleLimitIsPassed() {
    Column full = withCards(limited(2, false), 2);

    Column.Admission admission = full.admit();

    assertEquals(3, admission.column().occupancy());
    assertTrue(admission.overLimit());
  }

  @Test
  void letsTheCardThatMayExceedPassTheStrictLimit() {
    Column full = withCards(limited(1, true), 1);

    assertThrows(BoardError.class,
        () -> full.admit(WipAdmission.WITHIN_LIMIT));
    Column.Admission admission = full.admit(WipAdmission.BEYOND_LIMIT);

    assertEquals(2, admission.column().occupancy());
    assertTrue(admission.overLimit());
  }

  @Test
  void warnsOnlyAboutTheCardThatPassedTheLimit() {
    CardId card = new CardId("card-1");
    Column.Admission inside = limited(1, true).admit();
    Column.Admission beyond = inside.column()
        .admit(WipAdmission.BEYOND_LIMIT);

    assertEquals(Optional.empty(), inside.exceededBy(card, BY));
    assertEquals(
        Optional.of(new CardFact.WipLimitExceeded(BY.occurrence("card-1"),
            "c-doing", 2, 1)),
        beyond.exceededBy(card, BY));
  }

  @Test
  void releasesACardThatLeft() {
    Column column = withCards(doing(), 2);
    Column empty = doing();

    assertEquals(1, column.release().occupancy());
    assertThrows(IllegalStateException.class, empty::release);
  }

  @Test
  void lockedColumnRefusesCardsComingInOrGoingOut() {
    Column locked = withCards(doing(), 1).lock(BY).state();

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

    WipLimit belowTheCards = new WipLimit(2, true);
    BoardError error = assertThrows(BoardError.class,
        () -> column.limitTo(belowTheCards, BY));

    assertEquals(Code.COLUMN_WIP_BELOW_OCCUPANCY, error.code());
    assertEquals(Optional.of(new WipLimit(3, true)),
        column.limitTo(new WipLimit(3, true), BY).state().wip());
  }

  @Test
  void isRemovedWithTheFactWhenItHasNoCards() {
    Column column = doing();

    Change<Column> removed = column.remove(BY);

    assertSame(column, removed.state());
    assertEquals(List.of(new ColumnRemoved(AT_DOING)), removed.facts());
  }

  @Test
  void refusesToBeRemovedWhileItHasCards() {
    Column occupied = withCards(doing(), 1);
    BoardError error = assertThrows(BoardError.class,
        () -> occupied.remove(BY));

    assertEquals(Code.COLUMN_HAS_CARDS, error.code());
  }

  @Test
  void rejectsOccupancyBelowZero() {
    ColumnId id = new ColumnId("c-1");
    Position first = Position.first();
    Revision unsaved = Revision.unsaved();

    assertThrows(IllegalArgumentException.class,
        () -> new Column(id, BOARD, "A fazer", first, Optional.empty(), false,
            false, -1, Optional.empty(), unsaved));
  }

  @Test
  void refusesANameLongerThanTheLimit() {
    String tooLong = "x".repeat(Column.NAME_MAX_LENGTH + 1);

    ColumnId id = new ColumnId("c-1");
    Position first = Position.first();
    BoardError error = assertThrows(BoardError.class,
        () -> Column.create(id, BOARD, tooLong, first, BY));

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
