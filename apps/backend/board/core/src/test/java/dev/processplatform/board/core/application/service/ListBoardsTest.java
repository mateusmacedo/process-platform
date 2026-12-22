package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Revision;

class ListBoardsTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ListBoards listBoards = new ListBoards(purchases.grants,
      purchases.boards);

  private void storeNumberedBoards(int count) {
    for (int number = 1; number <= count; number++) {
      String name = String.format("Equipe %02d", number);
      purchases.boards.put(new Board(new BoardId("b-" + number), WORKSPACE,
          name, CodePrefix.standard(), BoardRules.none(), Optional.empty(),
          BoardLabels.none(), 1,
          0, Revision.unsaved()));
    }
  }

  @Test
  void listsTheBoardsByNameInPages() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    storeNumberedBoards(ListBoards.PAGE_SIZE);

    ListBoards.Page first = await(
        listBoards.execute(new ListBoards.Command(WORKSPACE, null)));
    ListBoards.Page last = await(listBoards
        .execute(new ListBoards.Command(WORKSPACE, first.nextCursor())));

    assertEquals(ListBoards.PAGE_SIZE, first.boards().size());
    assertEquals("Compras", first.boards().get(0).name());
    assertNotNull(first.nextCursor());
    assertEquals(1, last.boards().size());
    assertEquals("Equipe 20", last.boards().get(0).name());
    assertNull(last.nextCursor());
  }

  @Test
  void refusesWithoutTheReadPermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.CREATE,
        BoardPermission.UPDATE, BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN,
        listBoards.execute(new ListBoards.Command(WORKSPACE, null)));
  }
}
