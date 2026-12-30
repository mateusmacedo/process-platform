package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;

class CreateCardForEventStartDeletedWorkspaceTest {

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  @BeforeEach
  void bound() {
    purchases.bindings.put(WORKSPACE,
        OccurrenceSamples.binding(2, AutomatedMoveAtCapacity.EXCEED));
  }

  private Handling handle() {
    CreateCardForEventStart createCard = new CreateCardForEventStart(
        new OccurrencePorts(purchases.boards, purchases.columns,
            purchases.cards, purchases.bindings, purchases.waits,
            purchases.occurrences, new DeletedWorkspaces(closures, status)),
        () -> new dev.processplatform.board.core.domain.model.CardId(
            "card-new-1"),
        CLOCK);
    return await(createCard.execute(OccurrenceSamples
        .command(OccurrenceSamples.request("order:1"), "evt-1")));
  }

  private void assertRefusedWithoutACard(Handling handling) {
    assertEquals(Handling.refused("workspace_deleted"), handling);
    assertEquals(0, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }

  @Test
  void createsNoCardForAMarkedWorkspace() {
    await(
        closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
            "evt-9", NOW)));

    assertRefusedWithoutACard(handle());
  }

  @Test
  void createsNoCardForAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertRefusedWithoutACard(handle());
  }

  @Test
  void failsSoTheQueueDeliversAgainWhenTheStatusIsNotAnswered() {
    status.unavailable();

    assertThrows(IllegalStateException.class, this::handle);
    assertEquals(0, purchases.columns.get(WORKSPACE, DOING).occupancy());
  }
}
