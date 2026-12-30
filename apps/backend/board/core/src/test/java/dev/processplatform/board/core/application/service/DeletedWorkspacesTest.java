package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;

class DeletedWorkspacesTest {

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final DeletedWorkspaces deleted = new DeletedWorkspaces(closures,
      status);

  private void mark() {
    await(closures.markClosed(new WorkspaceClosure(WORKSPACE,
        new PersonId("p-9"), "evt-1", NOW)));
  }

  @Test
  void containsAMarkedWorkspaceWithoutAskingTheAccess() {
    mark();

    assertTrue(await(deleted.contains(WORKSPACE)));
    assertEquals(0, status.questions());
  }

  @Test
  void asksTheAccessWhenThereIsNoMark() {
    status.deleted();

    assertTrue(await(deleted.contains(WORKSPACE)));
    assertEquals(1, status.questions());
  }

  @Test
  void doesNotContainAnActiveWorkspace() {
    assertFalse(await(deleted.contains(WORKSPACE)));
  }

  @Test
  void marksOnlyWhatTheEventRecorded() {
    status.deleted();

    assertFalse(await(deleted.marked(WORKSPACE)));

    mark();

    assertTrue(await(deleted.marked(WORKSPACE)));
    assertEquals(0, status.questions());
  }
}
