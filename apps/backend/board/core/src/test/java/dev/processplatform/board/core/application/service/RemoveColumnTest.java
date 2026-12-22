package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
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

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnRemoved;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Revision;

class RemoveColumnTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final RemoveColumn removeColumn = new RemoveColumn(
      purchases.grants, purchases.boards, purchases.columns,
      purchases.bindings, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static RemoveColumn.Command remove(ColumnId column) {
    return new RemoveColumn.Command(WORKSPACE, ID, column, SAVED, REQUEST);
  }

  @Test
  void removesAnEmptyColumn() {
    await(removeColumn.execute(remove(DOING)));

    assertNull(purchases.columns.get(WORKSPACE, DOING));
    assertEquals(List.of(new ColumnRemoved(occurrence("c-doing"))),
        purchases.log.facts());
  }

  @Test
  void refusesAColumnWithCards() {
    Column busy = new Column(DOING, ID, "Fazendo",
        purchases.columns.get(WORKSPACE, DOING).position(), Optional.empty(),
        false, false, 2, Optional.empty(), SAVED);
    purchases.columns.put(WORKSPACE, busy);

    assertFails(Code.COLUMN_HAS_CARDS, removeColumn.execute(remove(DOING)));

    assertNotNull(purchases.columns.get(WORKSPACE, DOING));
  }

  @Test
  void refusesTheDoneColumn() {
    purchases.boards
        .put(PurchasesBoard.storedWithDoneColumn(DONE));

    assertFails(Code.CONFLICT, removeColumn.execute(remove(DONE)));
  }

  @Test
  void refusesTheLastColumnOfTheBoard() {
    await(removeColumn.execute(remove(TODO)));
    await(removeColumn.execute(remove(DOING)));

    assertFails(Code.CONFLICT, removeColumn.execute(remove(DONE)));
  }

  @Test
  void refusesAStaleRevision() {
    assertFails(Code.PRECONDITION_FAILED, removeColumn.execute(
        new RemoveColumn.Command(WORKSPACE, ID, DOING, Revision.unsaved(),
            REQUEST)));
  }

  @Test
  void answersNotFoundForAnUnknownColumn() {
    assertFails(Code.NOT_FOUND,
        removeColumn.execute(remove(new ColumnId("c-unknown"))));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ,
        BoardPermission.DELETE);

    assertFails(Code.FORBIDDEN, removeColumn.execute(remove(DOING)));
  }
}
