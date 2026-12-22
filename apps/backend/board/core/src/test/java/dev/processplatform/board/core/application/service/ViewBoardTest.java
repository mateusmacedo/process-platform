package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.orderType;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;

class ViewBoardTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ViewBoard viewBoard = new ViewBoard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cardTypes);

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
  void showsTheCardTypesInTheOrderTheyWereCreated() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    CardType asset = new CardType(new CardTypeId("t-asset"), ID, "Patrimônio",
        Color.SUCCESS, CardFields.none(), 0, NOW, SAVED);
    purchases.cardTypes.put(WORKSPACE, asset);
    purchases.cardTypes.put(WORKSPACE, orderType(0));

    ViewBoard.View view = await(
        viewBoard.execute(new ViewBoard.Command(WORKSPACE, ID)));

    assertEquals(List.of(orderType(0), asset), view.cardTypes().ordered());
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
