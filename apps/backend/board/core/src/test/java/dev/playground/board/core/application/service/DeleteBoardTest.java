package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.SAVED;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Revision;
import org.junit.jupiter.api.Test;

class DeleteBoardTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final DeleteBoard deleteBoard = new DeleteBoard(purchases.grants,
      purchases.boards);

  @Test
  void deletesABoardWithoutCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);

    await(deleteBoard.execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED)));

    assertNull(await(purchases.boards.find(WORKSPACE, ID)));
  }

  @Test
  void refusesABoardThatStillHasCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);
    purchases.boards.put(PurchasesBoard.stored(3));

    assertFails(Code.BOARD_HAS_CARDS,
        deleteBoard.execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED)));

    assertNotNull(await(purchases.boards.find(WORKSPACE, ID)));
  }

  @Test
  void refusesAStaleRevision() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);

    assertFails(Code.PRECONDITION_FAILED, deleteBoard.execute(
        new DeleteBoard.Command(WORKSPACE, ID, Revision.unsaved())));
  }

  @Test
  void refusesWithoutTheDeletePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.CREATE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN,
        deleteBoard.execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED)));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);

    assertFails(Code.NOT_FOUND, deleteBoard.execute(new DeleteBoard.Command(
        WORKSPACE, new BoardId("b-unknown"), SAVED)));
  }
}
