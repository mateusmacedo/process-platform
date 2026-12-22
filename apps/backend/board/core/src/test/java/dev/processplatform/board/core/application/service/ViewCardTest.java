package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Position;

class ViewCardTest {

  private static final CardId COFFEE = new CardId("card-7");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ViewCard viewCard = new ViewCard(purchases.grants,
      purchases.boards, purchases.cards);
  private final Card stored = PurchasesBoard.card(COFFEE, TODO, 7,
      Position.first(), "Comprar café");

  ViewCardTest() {
    purchases.cards.put(WORKSPACE, stored);
  }

  @Test
  void showsTheCardWithItsCode() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    CardView view = await(
        viewCard.execute(new ViewCard.Command(WORKSPACE, COFFEE)));

    assertEquals(stored, view.card());
    assertEquals("QD-7", view.code());
  }

  @Test
  void followsTheCurrentPrefixOfTheBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    Board board = purchases.boards.get(WORKSPACE, PurchasesBoard.ID);
    purchases.boards.put(new Board(board.id(), board.workspace(), board.name(),
        new CodePrefix("CMP"), board.rules(), board.doneColumn(),
        board.labels(),
        board.nextNumber(), board.cardCount(), board.revision()));

    CardView view = await(
        viewCard.execute(new ViewCard.Command(WORKSPACE, COFFEE)));

    assertEquals("CMP-7", view.code());
  }

  @Test
  void refusesWithoutTheReadPermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN,
        viewCard.execute(new ViewCard.Command(WORKSPACE, COFFEE)));
  }

  @Test
  void answersNotFoundForACardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.READ);

    assertFails(Code.NOT_FOUND,
        viewCard.execute(new ViewCard.Command(OTHER_WORKSPACE, COFFEE)));
  }
}
