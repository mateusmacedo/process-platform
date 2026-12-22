package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardFact.BoardCreated;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.Revision;

class CreateBoardTest {

  private static final BoardId NEW_ID = new BoardId("b-new");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final CreateBoard createBoard = new CreateBoard(purchases.grants,
      purchases.boards, () -> NEW_ID, CLOCK);

  @Test
  void createsTheBoardWithTheFirstRevision() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE);

    Board created = await(createBoard.execute(new CreateBoard.Command(
        WORKSPACE, " Vendas ", new CodePrefix("VD"), REQUEST)));

    assertEquals(NEW_ID, created.id());
    assertEquals("Vendas", created.name());
    assertEquals(new CodePrefix("VD"), created.codePrefix());
    assertEquals(new Revision(1), created.revision());
    assertEquals(created, await(purchases.boards.find(WORKSPACE, NEW_ID)));
    assertEquals(List.of(new BoardCreated(new Occurrence("w-1", "b-new",
        FixedGrants.ANA.value(), PurchasesBoard.NOW.toString()), "Vendas",
        "VD")), purchases.log.facts());
    assertEquals(List.of(REQUEST.by(Actor.of(FixedGrants.ANA))),
        purchases.log.contexts());
  }

  @Test
  void refusesWithoutTheCreatePermissionAndSavesNothing() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.UPDATE, BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN, createBoard.execute(new CreateBoard.Command(
        WORKSPACE, "Vendas", CodePrefix.standard(), REQUEST)));

    assertNull(await(purchases.boards.find(WORKSPACE, NEW_ID)));
  }

  @Test
  void refusesANameAlreadyTakenWithoutCountingCaseOrAccents() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE);

    assertFails(Code.CONFLICT, createBoard.execute(new CreateBoard.Command(
        WORKSPACE, " cômpras ", CodePrefix.standard(), REQUEST)));
  }

  @Test
  void acceptsANameTakenOnlyInAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.CREATE);

    Board created = await(createBoard.execute(new CreateBoard.Command(
        OTHER_WORKSPACE, "Compras", CodePrefix.standard(), REQUEST)));

    assertEquals(OTHER_WORKSPACE, created.workspace());
  }

  @Test
  void refusesABlankName() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE);

    assertFails(Code.INVALID_INPUT, createBoard.execute(
        new CreateBoard.Command(WORKSPACE, "  ", CodePrefix.standard(),
            REQUEST)));
  }
}
