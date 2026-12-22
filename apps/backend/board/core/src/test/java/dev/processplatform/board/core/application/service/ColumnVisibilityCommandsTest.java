package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.columnTarget;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnHidden;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnShown;

class ColumnVisibilityCommandsTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final HideColumn hideColumn = new HideColumn(purchases.grants,
      purchases.boards, purchases.columns, CLOCK);
  private final ShowColumn showColumn = new ShowColumn(purchases.grants,
      purchases.boards, purchases.columns, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  @Test
  void hidesAColumnWhileAnotherStaysVisibleAndShowsItAgain() {
    Column hidden = await(
        hideColumn.execute(columnTarget(DOING, Optional.empty())));
    Column shown = await(
        showColumn.execute(columnTarget(DOING, Optional.empty())));

    assertTrue(hidden.hidden());
    assertFalse(shown.hidden());
    assertEquals(SAVED.next().next(), shown.revision());
    assertEquals(List.of(new ColumnHidden(occurrence("c-doing")),
        new ColumnShown(occurrence("c-doing"))), purchases.log.facts());
  }

  @Test
  void refusesHidingTheLastVisibleColumn() {
    purchases.storeColumn(TODO, Optional.empty(), true, false, 0);
    purchases.storeColumn(DOING, Optional.empty(), true, false, 0);

    assertFails(Code.CONFLICT,
        hideColumn.execute(columnTarget(DONE, Optional.empty())));
  }

  @Test
  void hidingAHiddenColumnSavesNothingEvenWhenItIsTheOnlyOne() {
    purchases.storeColumn(TODO, Optional.empty(), true, false, 0);
    purchases.storeColumn(DOING, Optional.empty(), true, false, 0);

    Column same = await(
        hideColumn.execute(columnTarget(DOING, Optional.empty())));

    assertTrue(same.hidden());
    assertEquals(SAVED, same.revision());
    assertTrue(purchases.log.facts().isEmpty());
  }
}
