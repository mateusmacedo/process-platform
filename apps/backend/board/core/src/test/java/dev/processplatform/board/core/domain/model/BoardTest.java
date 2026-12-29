package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardFact.BoardCreated;
import dev.processplatform.board.core.domain.model.BoardFact.BoardDeleted;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRenamed;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRuleDisabled;
import dev.processplatform.board.core.domain.model.BoardFact.BoardRuleEnabled;
import dev.processplatform.board.core.domain.model.BoardFact.CodePrefixChanged;
import dev.processplatform.board.core.domain.model.BoardFact.DoneColumnChosen;
import dev.processplatform.board.core.domain.model.BoardFact.DoneColumnCleared;

class BoardTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final BoardId ID = new BoardId("b-1");
  private static final ColumnId DONE = new ColumnId("c-done");
  private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  private static final Authorship BY = new Authorship(WORKSPACE,
      Actor.of(new PersonId("p-ana")), NOW);
  private static final Occurrence AT_BOARD = new Occurrence("w-1", "b-1",
      "p-ana", "2026-12-05T12:00:00Z");

  private static Board compras() {
    return Board.create(ID, " Compras ", CodePrefix.standard(), BY).state();
  }

  @Test
  void startsWithoutRulesCardsOrDoneColumn() {
    Change<Board> created = Board.create(ID, " Compras ",
        CodePrefix.standard(), BY);
    Board board = created.state();

    assertEquals("Compras", board.name());
    assertEquals(WORKSPACE, board.workspace());
    assertEquals(BoardRules.none(), board.rules());
    assertEquals(Optional.empty(), board.doneColumn());
    assertEquals(1, board.nextNumber());
    assertEquals(0, board.cardCount());
    assertEquals(Revision.unsaved(), board.revision());
    assertEquals(List.of(new BoardCreated(AT_BOARD, "Compras", "QD")),
        created.facts());
  }

  @Test
  void requiresAName() {
    CodePrefix prefix = CodePrefix.standard();
    BoardError error = assertThrows(BoardError.class,
        () -> Board.create(ID, "  ", prefix, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesANameLongerThanTheLimit() {
    String tooLong = "x".repeat(Board.NAME_MAX_LENGTH + 1);

    CodePrefix prefix = CodePrefix.standard();
    BoardError error = assertThrows(BoardError.class,
        () -> Board.create(ID, tooLong, prefix, BY));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void comparesNamesWithoutSpacesCaseOrAccents() {
    Board accented = Board.create(new BoardId("b-2"), "  CÔMPRAS  ",
        CodePrefix.standard(), BY).state();

    assertEquals("compras", accented.nameKey());
    assertEquals(compras().nameKey(), accented.nameKey());
  }

  @Test
  void renamesWithTheFactOfTheNewName() {
    Change<Board> renamed = compras().rename(" Pedidos ", BY);

    assertEquals("Pedidos", renamed.state().name());
    assertEquals(List.of(new BoardRenamed(AT_BOARD, "Pedidos")),
        renamed.facts());
  }

  @Test
  void keepsTheSameNameWithoutAFact() {
    Board board = compras();

    Change<Board> same = board.rename("Compras ", BY);

    assertSame(board, same.state());
    assertTrue(same.isEmpty());
  }

  @Test
  void changesTheCodePrefixOnlyWhenItIsAnother() {
    Board board = compras();

    Change<Board> changed = board.changeCodePrefix(new CodePrefix("PD"), BY);

    assertEquals("PD", changed.state().codePrefix().value());
    assertEquals(List.of(new CodePrefixChanged(AT_BOARD, "PD")),
        changed.facts());
    assertTrue(board.changeCodePrefix(CodePrefix.standard(), BY).isEmpty());
  }

  @Test
  void choosesAndClearsTheDoneColumn() {
    Change<Board> chosen = compras().chooseDoneColumn(DONE, BY);
    Change<Board> cleared = chosen.state().clearDoneColumn(BY);

    assertTrue(chosen.state().isDoneColumn(DONE));
    assertFalse(chosen.state().isDoneColumn(new ColumnId("c-other")));
    assertEquals(List.of(new DoneColumnChosen(AT_BOARD, "c-done")),
        chosen.facts());
    assertEquals(Optional.empty(), cleared.state().doneColumn());
    assertEquals(List.of(new DoneColumnCleared(AT_BOARD)), cleared.facts());
  }

  @Test
  void choosingTheSameDoneColumnOrClearingNoneChangesNothing() {
    Board withDone = compras().chooseDoneColumn(DONE, BY).state();

    assertTrue(withDone.chooseDoneColumn(DONE, BY).isEmpty());
    assertTrue(compras().clearDoneColumn(BY).isEmpty());
    assertFalse(compras().isDoneColumn(DONE));
  }

  @Test
  void enablesAndDisablesARule() {
    BoardRule rule = BoardRule.PARENT_WAITS_CHILDREN;

    Change<Board> enabled = compras().enableRule(rule, BY);
    Change<Board> disabled = enabled.state().disableRule(rule, BY);

    assertTrue(enabled.state().rules().isOn(rule));
    assertEquals(
        List.of(new BoardRuleEnabled(AT_BOARD, "PARENT_WAITS_CHILDREN")),
        enabled.facts());
    assertFalse(disabled.state().rules().isOn(rule));
    assertEquals(
        List.of(new BoardRuleDisabled(AT_BOARD, "PARENT_WAITS_CHILDREN")),
        disabled.facts());
  }

  @Test
  void enablingAnEnabledRuleOrDisablingAnOffRuleChangesNothing() {
    BoardRule rule = BoardRule.DONE_WAITS_BLOCKERS;
    Board enabled = compras().enableRule(rule, BY).state();

    assertTrue(enabled.enableRule(rule, BY).isEmpty());
    assertTrue(compras().disableRule(rule, BY).isEmpty());
  }

  @Test
  void refusesALimitOnlyOnTheDoneColumn() {
    Board withDone = compras().chooseDoneColumn(DONE, BY).state();

    withDone.requireLimitAllowed(new ColumnId("c-other"));
    BoardError error = assertThrows(BoardError.class,
        () -> withDone.requireLimitAllowed(DONE));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void refusesToLoseTheDoneColumn() {
    Board withDone = compras().chooseDoneColumn(DONE, BY).state();

    withDone.requireNotDone(new ColumnId("c-other"));
    BoardError error = assertThrows(BoardError.class,
        () -> withDone.requireNotDone(DONE));

    assertEquals(Code.CONFLICT, error.code());
  }

  @Test
  void numbersEachNewCardAndCountsIt() {
    Board.NumberedCard first = compras().numberNextCard();
    Board.NumberedCard second = first.board().numberNextCard();

    assertEquals(1, first.number());
    assertEquals(2, second.number());
    assertEquals(3, second.board().nextNumber());
    assertEquals(2, second.board().cardCount());
  }

  @Test
  void isDeletedWithTheFactWhenItHasNoCards() {
    Board board = compras();

    Change<Board> deleted = board.delete(BY);

    assertSame(board, deleted.state());
    assertEquals(List.of(new BoardDeleted(AT_BOARD)), deleted.facts());
  }

  @Test
  void refusesToBeDeletedWhileItHasCards() {
    Board withCard = compras().numberNextCard().board();

    BoardError error = assertThrows(BoardError.class,
        () -> withCard.delete(BY));

    assertEquals(Code.BOARD_HAS_CARDS, error.code());
  }

  @Test
  void rejectsCountersOutOfRange() {
    CodePrefix prefix = CodePrefix.standard();
    BoardRules rules = BoardRules.none();
    Optional<ColumnId> noDoneColumn = Optional.empty();
    BoardLabels labels = BoardLabels.none();
    Revision unsaved = Revision.unsaved();

    assertThrows(IllegalArgumentException.class,
        () -> new Board(ID, WORKSPACE, "Compras", prefix, rules, noDoneColumn,
            labels, 0, 0, unsaved));
    assertThrows(IllegalArgumentException.class,
        () -> new Board(ID, WORKSPACE, "Compras", prefix, rules, noDoneColumn,
            labels, 1, -1, unsaved));
    assertThrows(NullPointerException.class,
        () -> new Board(ID, WORKSPACE, "Compras", prefix, rules, null, labels,
            1, 0, unsaved));
  }
}
