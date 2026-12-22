package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Position;

class ListCardsTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ListCards listCards = new ListCards(purchases.grants,
      purchases.boards, purchases.cards);

  private void store(int count, ColumnId column) {
    Position position = Position.first();
    for (int number = 1; number <= count; number++) {
      purchases.cards.put(WORKSPACE,
          PurchasesBoard.card(new CardId(column.value() + "-" + number),
              column, number, position, "Cartão " + number));
      position = Position.after(position).orElseThrow();
    }
  }

  private ListCards.Page list(String query, String cursor) {
    return await(listCards.execute(
        new ListCards.Command(WORKSPACE, ID, TODO, query, cursor)));
  }

  private static List<String> titles(ListCards.Page page) {
    return page.cards().stream().map(view -> view.card().title()).toList();
  }

  @Test
  void listsTheCardsOfTheColumnInOrder() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    store(3, TODO);
    store(1, DOING);

    ListCards.Page page = list(null, null);

    assertEquals(List.of("Cartão 1", "Cartão 2", "Cartão 3"), titles(page));
    assertEquals("QD-1", page.cards().get(0).code());
    assertNull(page.nextCursor());
  }

  @Test
  void pagesThroughALongColumn() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    store(ListCards.PAGE_SIZE + 5, TODO);

    ListCards.Page first = list(null, null);
    ListCards.Page second = list(null, first.nextCursor());

    assertEquals(ListCards.PAGE_SIZE, first.cards().size());
    assertNotNull(first.nextCursor());
    assertEquals(5, second.cards().size());
    assertEquals("Cartão 21", titles(second).get(0));
    assertNull(second.nextCursor());
  }

  @Test
  void searchesByTitleAndCode() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    store(12, TODO);

    assertEquals(List.of("Cartão 12"), titles(list("CARTAO 12", null)));
    assertEquals(List.of("Cartão 3"), titles(list("qd-3", null)));
  }

  @Test
  void refusesAQueryLongerThanTheLimit() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    String tooLong = "x".repeat(CardSearch.QUERY_MAX_LENGTH + 1);

    assertFails(Code.INVALID_INPUT, listCards.execute(
        new ListCards.Command(WORKSPACE, ID, TODO, tooLong, null)));
  }

  @Test
  void refusesWithoutTheReadPermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN, listCards
        .execute(new ListCards.Command(WORKSPACE, ID, TODO, null, null)));
  }

  @Test
  void answersNotFoundForAnUnknownBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.NOT_FOUND, listCards.execute(new ListCards.Command(
        WORKSPACE, new BoardId("b-unknown"), TODO, null, null)));
  }
}
