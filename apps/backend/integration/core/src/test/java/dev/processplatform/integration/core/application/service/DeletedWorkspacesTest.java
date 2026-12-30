package dev.processplatform.integration.core.application.service;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.WorkspaceClosure;

class DeletedWorkspacesTest {

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final DeletedWorkspaces deleted = new DeletedWorkspaces(closures,
      status);

  @Test
  void answersFromTheMarkWithoutAskingTheAccess() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, ACTOR, "evt-1", NOW))
        .await().indefinitely();

    assertTrue(deleted.contains(WORKSPACE).await().indefinitely());
    assertEquals(0, status.questions());
  }

  @Test
  void asksTheAccessWhenThereIsNoMark() {
    status.deleted();

    assertTrue(deleted.contains(WORKSPACE).await().indefinitely());
    assertEquals(1, status.questions());
  }

  @Test
  void doesNotContainAnActiveWorkspace() {
    assertFalse(deleted.contains(WORKSPACE).await().indefinitely());
  }
}
