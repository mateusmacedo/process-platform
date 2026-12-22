package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.columnTarget;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact.WipLimitRemoved;
import dev.processplatform.board.core.domain.model.ColumnFact.WipLimitSet;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WipLimit;

class WipLimitCommandsTest {

  private static final WipLimit THREE = new WipLimit(3, true);

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final SetWipLimit setWipLimit = new SetWipLimit(purchases.grants,
      purchases.boards, purchases.columns, CLOCK);
  private final RemoveWipLimit removeWipLimit = new RemoveWipLimit(
      purchases.grants, purchases.boards, purchases.columns, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private static SetWipLimit.Command limit(ColumnId column, WipLimit wip) {
    return new SetWipLimit.Command(columnTarget(column, Optional.empty()),
        wip);
  }

  @Test
  void setsTheLimitWithTheFact() {
    Column limited = await(setWipLimit.execute(limit(DOING, THREE)));

    assertEquals(Optional.of(THREE), limited.wip());
    assertEquals(SAVED.next(), limited.revision());
    assertEquals(
        List.of(new WipLimitSet(occurrence("c-doing"), ID.value(), 3, true)),
        purchases.log.facts());
  }

  @Test
  void removesTheLimitWithTheFact() {
    purchases.storeColumn(DOING, Optional.of(THREE), false, false, 0);

    Column unlimited = await(removeWipLimit
        .execute(columnTarget(DOING, Optional.of(SAVED))));

    assertEquals(Optional.empty(), unlimited.wip());
    assertEquals(
        List.of(new WipLimitRemoved(occurrence("c-doing"), ID.value())),
        purchases.log.facts());
  }

  @Test
  void removingAnAbsentLimitSavesNothing() {
    Column same = await(
        removeWipLimit.execute(columnTarget(DOING, Optional.empty())));

    assertEquals(SAVED, same.revision());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void refusesALimitOnTheDoneColumn() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));

    assertFails(Code.CONFLICT, setWipLimit.execute(limit(DONE, THREE)));
  }

  @Test
  void refusesALimitBelowTheCardsAlreadyInTheColumn() {
    purchases.storeColumn(DOING, Optional.empty(), false, false, 4);

    assertFails(Code.COLUMN_WIP_BELOW_OCCUPANCY,
        setWipLimit.execute(limit(DOING, THREE)));
  }
}
