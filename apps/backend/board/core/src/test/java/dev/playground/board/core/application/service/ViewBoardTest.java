package dev.playground.board.core.application.service;

import static dev.playground.board.core.application.service.PurchasesBoard.ID;
import static dev.playground.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.playground.board.core.application.service.PurchasesBoard.assertFails;
import static dev.playground.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Column;
import java.util.List;
import org.junit.jupiter.api.Test;

class ViewBoardTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ViewBoard viewBoard = new ViewBoard(purchases.grants,
      purchases.boards, purchases.columns);

  @Test
  void showsTheBoardWithItsColumnsInOrder() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    ViewBoard.View view = await(
        viewBoard.execute(new ViewBoard.Command(WORKSPACE, ID)));

    assertEquals(PurchasesBoard.stored(0), view.board());
    assertEquals(List.of("A fazer", "Fazendo", "Feito"),
        view.columns().ordered().stream().map(Column::name).toList());
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.NOT_FOUND, viewBoard.execute(
        new ViewBoard.Command(WORKSPACE, new BoardId("b-unknown"))));
  }

  @Test
  void answersNotFoundForTheBoardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.READ);

    assertFails(Code.NOT_FOUND,
        viewBoard.execute(new ViewBoard.Command(OTHER_WORKSPACE, ID)));
  }

  @Test
  void refusesWithoutTheReadPermissionBeforeLookingForTheBoard() {
    assertFails(Code.FORBIDDEN, viewBoard.execute(
        new ViewBoard.Command(WORKSPACE, new BoardId("b-unknown"))));
  }
}
