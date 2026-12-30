package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.CapacitySamples.strict;
import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;

class CapacityWaitsDeletedWorkspaceTest {

  private static final Instant LONG_AGO = NOW.minus(Duration.ofHours(25));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final DeletedWorkspaces deleted = new DeletedWorkspaces(closures,
      status);

  private void mark() {
    await(
        closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
            "evt-9", NOW)));
  }

  private void waitingWithAFreeSlot(Instant since) {
    strict(purchases, DOING, 1, 0);
    CapacitySamples.waiting(purchases, "card-1", 1, since, "evt-a");
  }

  private void admitFromTheStream() {
    await(new AdmitCapacityWaits(purchases.boards, purchases.columns,
        purchases.cards, purchases.waits, CLOCK, deleted)
        .execute(AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, DOING)));
  }

  private ReconcileCapacityWaits.Report reconcile() {
    return await(new ReconcileCapacityWaits(purchases.boards,
        purchases.columns, purchases.cards, purchases.waits, CLOCK, deleted,
        (workspace, cause) -> {
        }).execute());
  }

  private void assertStillWaiting() {
    CardId card = new CardId("card-1");
    assertEquals(TODO, purchases.cards.get(WORKSPACE, card).column());
    assertEquals(CapacityWait.State.WAITING, purchases.cards
        .get(WORKSPACE, card).capacityWait().orElseThrow().state());
    assertEquals(1, purchases.waits.queued().size());
  }

  @Test
  void theStreamDoesNotAdmitTheWaitOfAMarkedWorkspace() {
    waitingWithAFreeSlot(NOW.minusSeconds(30));
    mark();

    admitFromTheStream();

    assertStillWaiting();
  }

  @Test
  void theStreamAsksOnlyTheMark() {
    waitingWithAFreeSlot(NOW.minusSeconds(30));
    status.deleted();

    admitFromTheStream();

    assertEquals(DOING,
        purchases.cards.get(WORKSPACE, new CardId("card-1")).column());
    assertEquals(0, status.questions());
  }

  @Test
  void theReconcilerSkipsTheQueueAndTheExpiryOfAMarkedWorkspace() {
    waitingWithAFreeSlot(LONG_AGO);
    mark();

    ReconcileCapacityWaits.Report report = reconcile();

    assertStillWaiting();
    assertEquals(0, report.admitted());
    assertEquals(0, report.expired());
  }

  @Test
  void theReconcilerSkipsTheQueueOfAWorkspaceTheAccessSaysIsDeleted() {
    waitingWithAFreeSlot(LONG_AGO);
    status.deleted();

    reconcile();

    assertStillWaiting();
  }

  @Test
  void theReconcilerCountsAsFailedTheQueueItCouldNotCheck() {
    waitingWithAFreeSlot(LONG_AGO);
    status.unavailable();

    ReconcileCapacityWaits.Report report = reconcile();

    assertStillWaiting();
    assertTrue(report.failed() > 0);
  }
}
