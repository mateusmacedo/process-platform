package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BoardTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ColumnId DONE = new ColumnId("c-done");

  private static Board compras() {
    return Board.create(new BoardId("b-1"), WORKSPACE, " Compras ",
        CodePrefix.standard());
  }

  @Test
  void startsWithoutRulesCardsOrDoneColumn() {
    Board board = compras();

    assertEquals("Compras", board.name());
    assertEquals(BoardRules.none(), board.rules());
    assertEquals(Optional.empty(), board.doneColumn());
    assertEquals(1, board.nextNumber());
    assertEquals(0, board.cardCount());
    assertEquals(Revision.unsaved(), board.revision());
  }

  @Test
  void requiresAName() {
    BoardError error = assertThrows(BoardError.class,
        () -> Board.create(new BoardId("b-1"), WORKSPACE, "  ",
            CodePrefix.standard()));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesANameLongerThanTheLimit() {
    String tooLong = "x".repeat(Board.NAME_MAX_LENGTH + 1);

    BoardError error = assertThrows(BoardError.class, () -> Board
        .create(new BoardId("b-1"), WORKSPACE, tooLong, CodePrefix.standard()));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void comparesNamesWithoutSpacesCaseOrAccents() {
    Board accented = Board.create(new BoardId("b-2"), WORKSPACE,
        "  CÔMPRAS  ", CodePrefix.standard());

    assertEquals("compras", accented.nameKey());
    assertEquals(compras().nameKey(), accented.nameKey());
  }

  @Test
  void changesNamePrefixRulesAndDoneColumn() {
    BoardRules rules = new BoardRules(Set.of(BoardRule.PARENT_WAITS_CHILDREN));

    Board configured = compras().renamed("Pedidos")
        .withCodePrefix(new CodePrefix("PD")).withRules(rules)
        .withDoneColumn(Optional.of(DONE));

    assertEquals("Pedidos", configured.name());
    assertEquals("PD", configured.codePrefix().value());
    assertEquals(rules, configured.rules());
    assertTrue(configured.isDoneColumn(DONE));
    assertFalse(configured.isDoneColumn(new ColumnId("c-other")));
    assertFalse(compras().isDoneColumn(DONE));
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
  void refusesToBeRemovedWhileItHasCards() {
    compras().requireRemovable();
    Board withCard = compras().numberNextCard().board();

    BoardError error = assertThrows(BoardError.class,
        withCard::requireRemovable);

    assertEquals(Code.BOARD_HAS_CARDS, error.code());
  }

  @Test
  void rejectsCountersOutOfRange() {
    BoardId id = new BoardId("b-1");
    CodePrefix prefix = CodePrefix.standard();
    BoardRules rules = BoardRules.none();

    assertThrows(IllegalArgumentException.class,
        () -> new Board(id, WORKSPACE, "Compras", prefix, rules,
            Optional.empty(), 0, 0, Revision.unsaved()));
    assertThrows(IllegalArgumentException.class,
        () -> new Board(id, WORKSPACE, "Compras", prefix, rules,
            Optional.empty(), 1, -1, Revision.unsaved()));
    assertThrows(NullPointerException.class,
        () -> new Board(id, WORKSPACE, "Compras", prefix, rules, null, 1, 0,
            Revision.unsaved()));
  }
}
