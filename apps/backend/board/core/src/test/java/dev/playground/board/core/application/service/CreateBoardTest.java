package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.Revision;
import org.junit.jupiter.api.Test;

class CreateBoardTest {

  private static final BoardId NEW_ID = new BoardId("b-new");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final CreateBoard createBoard = new CreateBoard(purchases.grants,
      purchases.boards, () -> NEW_ID);

  @Test
  void createsTheBoardWithTheFirstRevision() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE);

    Board created = await(createBoard.execute(new CreateBoard.Command(
        WORKSPACE, " Vendas ", new CodePrefix("VD"))));

    assertEquals(NEW_ID, created.id());
    assertEquals("Vendas", created.name());
    assertEquals(new CodePrefix("VD"), created.codePrefix());
    assertEquals(new Revision(1), created.revision());
    assertEquals(created, await(purchases.boards.find(WORKSPACE, NEW_ID)));
  }

  @Test
  void refusesWithoutTheCreatePermissionAndSavesNothing() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.UPDATE, BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN, createBoard.execute(new CreateBoard.Command(
        WORKSPACE, "Vendas", CodePrefix.standard())));

    assertNull(await(purchases.boards.find(WORKSPACE, NEW_ID)));
  }

  @Test
  void refusesANameAlreadyTakenWithoutCountingCaseOrAccents() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE);

    assertFails(Code.CONFLICT, createBoard.execute(new CreateBoard.Command(
        WORKSPACE, " cômpras ", CodePrefix.standard())));
  }

  @Test
  void acceptsANameTakenOnlyInAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.CREATE);

    Board created = await(createBoard.execute(new CreateBoard.Command(
        OTHER_WORKSPACE, "Compras", CodePrefix.standard())));

    assertEquals(OTHER_WORKSPACE, created.workspace());
  }

  @Test
  void refusesABlankName() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE);

    assertFails(Code.INVALID_INPUT, createBoard.execute(
        new CreateBoard.Command(WORKSPACE, "  ", CodePrefix.standard())));
  }
}
