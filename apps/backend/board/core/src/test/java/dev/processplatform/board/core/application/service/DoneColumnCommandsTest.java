package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.boardTarget;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact.DoneColumnChosen;
import dev.processplatform.board.core.domain.model.BoardFact.DoneColumnCleared;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WipLimit;

class DoneColumnCommandsTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ChooseDoneColumn chooseDoneColumn = new ChooseDoneColumn(
      purchases.grants, purchases.boards, purchases.columns, CLOCK);
  private final ClearDoneColumn clearDoneColumn = new ClearDoneColumn(
      purchases.grants, purchases.boards, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static ChooseDoneColumn.Command choose(ColumnId column) {
    return new ChooseDoneColumn.Command(boardTarget(Optional.empty()), column);
  }

  @Test
  void choosesTheDoneColumnAmongTheColumnsOfTheBoard() {
    Board board = await(chooseDoneColumn.execute(choose(DONE)));

    assertTrue(board.isDoneColumn(DONE));
    assertEquals(SAVED.next(), board.revision());
    assertEquals(
        List.of(new DoneColumnChosen(occurrence("b-compras"), "c-done")),
        purchases.log.facts());
  }

  @Test
  void choosingTheCurrentDoneColumnSavesNothing() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));

    Board board = await(chooseDoneColumn.execute(choose(DONE)));

    assertEquals(SAVED, board.revision());
    assertEquals(0, purchases.boards.saves());
  }

  @Test
  void refusesADoneColumnFromAnotherBoard() {
    assertFails(Code.INVALID_INPUT,
        chooseDoneColumn.execute(choose(new ColumnId("c-elsewhere"))));
  }

  @Test
  void refusesADoneColumnThatHasACardLimit() {
    purchases.storeColumn(DOING, Optional.of(new WipLimit(3, true)), false,
        false, 0);

    assertFails(Code.CONFLICT, chooseDoneColumn.execute(choose(DOING)));
  }

  @Test
  void leavesTheBoardWithoutDoneColumn() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));

    Board board = await(
        clearDoneColumn.execute(boardTarget(Optional.of(SAVED))));

    assertEquals(Optional.empty(), board.doneColumn());
    assertEquals(List.of(new DoneColumnCleared(occurrence("b-compras"))),
        purchases.log.facts());
  }

  @Test
  void clearingWithoutDoneColumnSavesNothing() {
    Board board = await(clearDoneColumn.execute(boardTarget(Optional.empty())));

    assertEquals(SAVED, board.revision());
    assertTrue(purchases.log.facts().isEmpty());
  }
}
