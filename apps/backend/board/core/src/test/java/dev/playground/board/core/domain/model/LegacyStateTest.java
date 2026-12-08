package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.BoardLegacyStored;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyCleared;
import dev.playground.board.core.domain.model.LegacyFact.CardLegacyStored;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LegacyStateTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), Instant.parse("2026-12-06T12:00:00Z"));
  private static final String RUN = "{\"definitionId\":\"d-1\",\"version\":2}";
  private static final LegacyValue PROCESS = new LegacyValue(
      LegacyField.PROCESS, RUN);
  private static final LegacyValue BINDINGS = new LegacyValue(
      LegacyField.BINDINGS, "{\"startBindings\":[]}");

  private static Card card() {
    return new Card(new CardId("card-1"), new BoardId("b-1"),
        new ColumnId("c-todo"), 1, Position.first(), "Comprar café", "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), Optional.empty(), 0,
        new Revision(1));
  }

  private static Board board() {
    return new Board(new BoardId("b-1"), WORKSPACE, "Compras",
        CodePrefix.standard(), BoardRules.none(), Optional.empty(),
        BoardLabels.none(), 2, 1, new Revision(1));
  }

  private static Card withRun() {
    return CardLegacy.storeLegacy(card(), PROCESS, BY).state();
  }

  @Test
  void storesTheValueOfTheCardWithTheNameOfTheField() {
    Change<Card> stored = CardLegacy.storeLegacy(card(), PROCESS, BY);

    assertEquals(Optional.of(RUN),
        stored.state().legacy().value(LegacyField.PROCESS));
    assertEquals(List.of(new CardLegacyStored(BY.occurrence("card-1"),
        "legacyProcess")), stored.facts());
  }

  @Test
  void keepsTheSameValueWithoutFact() {
    Card stored = withRun();

    assertTrue(CardLegacy.storeLegacy(stored, PROCESS, BY).isEmpty());
  }

  @Test
  void replacesTheValueOfTheField() {
    LegacyValue next = new LegacyValue(LegacyField.PROCESS,
        "{\"definitionId\":\"d-1\",\"version\":3}");

    Change<Card> replaced = CardLegacy.storeLegacy(withRun(), next, BY);

    assertEquals(Optional.of(next.json()),
        replaced.state().legacy().value(LegacyField.PROCESS));
    assertEquals(1, replaced.facts().size());
  }

  @Test
  void clearsTheFieldOfTheCard() {
    Change<Card> cleared = CardLegacy.clearLegacy(withRun(),
        LegacyField.PROCESS, BY);

    assertEquals(LegacyFields.none(), cleared.state().legacy());
    assertEquals(List.of(new CardLegacyCleared(BY.occurrence("card-1"),
        "legacyProcess")), cleared.facts());
  }

  @Test
  void clearsNothingWithoutTheField() {
    assertTrue(
        CardLegacy.clearLegacy(card(), LegacyField.STEP_OF, BY).isEmpty());
  }

  @Test
  void refusesTheFieldOfTheBoardOnTheCardAndTheOtherWayAround() {
    Card card = card();
    Board board = board();

    assertThrows(IllegalArgumentException.class,
        () -> CardLegacy.storeLegacy(card, BINDINGS, BY));
    assertThrows(IllegalArgumentException.class,
        () -> CardLegacy.clearLegacy(card, LegacyField.BINDINGS, BY));
    assertThrows(IllegalArgumentException.class,
        () -> board.storeLegacy(PROCESS, BY));
    assertThrows(IllegalArgumentException.class,
        () -> board.clearLegacy(LegacyField.STEP_OF, BY));
  }

  @Test
  void keepsTheFieldsAcrossTheOtherChangesOfTheCard() {
    Card stored = withRun();

    Card retitled = stored.retitle("Comprar chá", BY).state();
    Card moved = retitled
        .moveTo(new ColumnId("c-doing"), Position.first(), BY).state();
    Card archived = CardArchiving.archiveWith(moved, moved, BY).state();
    Card restored = CardArchiving
        .restoreWith(archived, archived, new ColumnId("c-todo"),
            Position.first(), BoardLabels.none(), BY)
        .state();

    assertEquals(stored.legacy(), retitled.legacy());
    assertEquals(stored.legacy(), moved.legacy());
    assertEquals(stored.legacy(), archived.legacy());
    assertEquals(stored.legacy(), restored.legacy());
  }

  @Test
  void leavesTheFieldsOutOfTheCopy() {
    Card copy = new CardCopying(BoardLabels.none(), CodePrefix.standard(), BY)
        .copy(withRun(), new CardId("card-9"), 9, Position.first(),
            Optional.empty(), true)
        .state();

    assertSame(LegacyFields.none(), copy.legacy());
  }

  @Test
  void storesAndClearsTheBindingsOfTheBoard() {
    Change<Board> stored = board().storeLegacy(BINDINGS, BY);
    Change<Board> again = stored.state().storeLegacy(BINDINGS, BY);
    Change<Board> cleared = stored.state().clearLegacy(LegacyField.BINDINGS,
        BY);

    assertEquals(Optional.of(BINDINGS.json()),
        stored.state().legacy().value(LegacyField.BINDINGS));
    assertEquals(List.of(new BoardLegacyStored(BY.occurrence("b-1"),
        "legacyBindings")), stored.facts());
    assertTrue(again.isEmpty());
    assertEquals(LegacyFields.none(), cleared.state().legacy());
    assertEquals(List.of(new BoardLegacyCleared(BY.occurrence("b-1"),
        "legacyBindings")), cleared.facts());
    assertTrue(board().clearLegacy(LegacyField.BINDINGS, BY).isEmpty());
  }

  @Test
  void keepsTheBindingsAcrossTheOtherChangesOfTheBoard() {
    Board stored = board().storeLegacy(BINDINGS, BY).state();

    Board renamed = stored.rename("Compras da casa", BY).state();

    assertEquals(stored.legacy(), renamed.legacy());
  }
}
