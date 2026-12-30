package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;

class AdmitWaitingOccurrencesDeletedWorkspaceTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  @BeforeEach
  void oneOccurrenceWaiting() {
    purchases.bindings.put(WORKSPACE,
        OccurrenceSamples.binding(2, AutomatedMoveAtCapacity.WAIT));
    OccurrenceSamples.waiting(purchases, "order:1", NOW.minusSeconds(60));
  }

  private void admit() {
    AdmitWaitingOccurrences admit = new AdmitWaitingOccurrences(
        new OccurrencePorts(purchases.boards, purchases.columns,
            purchases.cards, purchases.bindings, purchases.waits,
            purchases.occurrences, new DeletedWorkspaces(closures, status)),
        () -> new CardId("card-new-1"), CLOCK, (workspace, cause) -> {
        });
    await(admit.execute(
        AdmitCapacityWaits.Command.inBoard(WORKSPACE, ID, DOING)));
  }

  private int cardsInDoing() {
    return purchases.columns.get(WORKSPACE, DOING).occupancy();
  }

  @Test
  void dropsTheOccurrenceOfAMarkedWorkspaceWithoutACard() {
    await(
        closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
            "evt-9", NOW)));

    admit();

    assertEquals(0, cardsInDoing());
    assertEquals(0, purchases.occurrences.queued().size());
  }

  @Test
  void dropsTheOccurrenceOfAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    admit();

    assertEquals(0, cardsInDoing());
    assertEquals(0, purchases.occurrences.queued().size());
  }

  @Test
  void keepsTheOccurrenceQueuedWithoutFailingWhenTheStatusIsNotAnswered() {
    status.unavailable();

    admit();

    assertEquals(0, cardsInDoing());
    assertEquals(1, purchases.occurrences.queued().size());
  }
}
