package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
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
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnLocked;
import dev.processplatform.board.core.domain.model.ColumnFact.ColumnUnlocked;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Revision;

class ColumnLockCommandsTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final LockColumn lockColumn = new LockColumn(purchases.grants,
      purchases.boards, purchases.columns, CLOCK);
  private final UnlockColumn unlockColumn = new UnlockColumn(
      purchases.grants, purchases.boards, purchases.columns, CLOCK);

  @BeforeEach
  void allowUpdates() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  @Test
  void locksAndUnlocksWithTheFacts() {
    Column locked = await(
        lockColumn.execute(columnTarget(DOING, Optional.of(SAVED))));
    Column unlocked = await(
        unlockColumn.execute(columnTarget(DOING, Optional.empty())));

    assertTrue(locked.locked());
    assertFalse(unlocked.locked());
    assertEquals(SAVED.next().next(), unlocked.revision());
    assertEquals(List.of(new ColumnLocked(occurrence("c-doing")),
        new ColumnUnlocked(occurrence("c-doing"))), purchases.log.facts());
  }

  @Test
  void lockingALockedColumnSavesNothing() {
    purchases.storeColumn(DOING, Optional.empty(), false, true, 0);

    Column same = await(
        lockColumn.execute(columnTarget(DOING, Optional.empty())));

    assertEquals(SAVED, same.revision());
    assertEquals(0, purchases.columns.saves());
  }

  @Test
  void locksEvenWhenACardChangedTheColumnAfterTheRead() {
    purchases.columns.interfere(() -> {
      purchases.touchColumn(DOING);
      purchases.columns.interfere(() -> {
      });
    });

    Column locked = await(
        lockColumn.execute(columnTarget(DOING, Optional.empty())));

    assertTrue(locked.locked());
    assertEquals(2, purchases.columns.saves());
  }

  @Test
  void answersConflictAfterTheLastAttempt() {
    purchases.columns.interfere(() -> purchases.touchColumn(DOING));

    assertFails(Code.CONFLICT,
        lockColumn.execute(columnTarget(DOING, Optional.empty())));
    assertEquals(WriteAttempts.ATTEMPTS, purchases.columns.saves());
  }

  @Test
  void refusesARevisionThatIsNotTheStoredOne() {
    assertFails(Code.PRECONDITION_FAILED, lockColumn
        .execute(columnTarget(DOING, Optional.of(new Revision(4)))));
  }

  @Test
  void answersNotFoundForAColumnOfAnotherBoard() {
    assertFails(Code.NOT_FOUND, lockColumn.execute(new ColumnTarget(WORKSPACE,
        new BoardId("b-none"), DOING, Optional.empty(),
        PurchasesBoard.REQUEST)));
    assertFails(Code.NOT_FOUND, lockColumn.execute(columnTarget(
        new ColumnId("c-elsewhere"),
        Optional.empty())));
  }

  @Test
  void refusesWithoutTheUpdatePermission() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN,
        lockColumn.execute(columnTarget(DOING, Optional.empty())));
    assertFalse(purchases.columns.get(WORKSPACE, DOING).locked());
  }
}
