package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardFact.BoardDeleted;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Revision;

class DeleteBoardTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final DeleteBoard deleteBoard = new DeleteBoard(purchases.grants,
      purchases.boards, purchases.bindings, CLOCK);

  @Test
  void deletesABoardWithoutCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);

    await(deleteBoard
        .execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED, REQUEST)));

    assertNull(await(purchases.boards.find(WORKSPACE, ID)));
    assertEquals(List.of(new BoardDeleted(occurrence("b-compras"))),
        purchases.log.facts());
  }

  @Test
  void refusesABoardThatStillHasCards() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);
    purchases.boards.put(PurchasesBoard.stored(3));

    assertFails(Code.BOARD_HAS_CARDS,
        deleteBoard
            .execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED, REQUEST)));

    assertNotNull(await(purchases.boards.find(WORKSPACE, ID)));
  }

  @Test
  void refusesABoardWithABindingThatStartsByEvent() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);
    purchases.bindings.put(WORKSPACE, BindingSamples.byEvent(ID,
        BindingSamples.REVIEW, 1, BindingSamples.byEvent(TODO),
        BindingSamples.timer("start-month")));

    BoardError refused = assertFails(Code.CONFLICT, deleteBoard
        .execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED, REQUEST)));

    assertTrue(refused.getMessage().contains("contract-review"));
    assertNotNull(await(purchases.boards.find(WORKSPACE, ID)));
  }

  @Test
  void deletesABoardWhoseBindingsOnlyStartByColumn() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);
    purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
        BindingSamples.REVIEW, 1, BindingSamples.terms(TODO)));

    await(deleteBoard
        .execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED, REQUEST)));

    assertNull(await(purchases.boards.find(WORKSPACE, ID)));
  }

  @Test
  void refusesAStaleRevision() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);

    assertFails(Code.PRECONDITION_FAILED, deleteBoard.execute(
        new DeleteBoard.Command(WORKSPACE, ID, Revision.unsaved(),
            REQUEST)));
  }

  @Test
  void refusesWithoutTheDeletePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.CREATE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN,
        deleteBoard
            .execute(new DeleteBoard.Command(WORKSPACE, ID, SAVED, REQUEST)));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.DELETE);

    assertFails(Code.NOT_FOUND, deleteBoard.execute(new DeleteBoard.Command(
        WORKSPACE, new BoardId("b-unknown"), SAVED, REQUEST)));
  }
}
