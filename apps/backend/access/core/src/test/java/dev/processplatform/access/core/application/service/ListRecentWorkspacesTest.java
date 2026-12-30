package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.KEY;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.WORKSPACE;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import org.junit.jupiter.api.Test;

class ListRecentWorkspacesTest {

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();
  private final InMemoryRecentWorkspaces recents = new InMemoryRecentWorkspaces();
  private final ListRecentWorkspaces list = new ListRecentWorkspaces(recents);

  ListRecentWorkspacesTest() {
    recents.receipts = legal.receipts;
  }

  @Test
  void listsNothingBeforeTheFirstChoice() {
    assertEquals(List.of(), await(list.execute(ANA, reachable())));
  }

  @Test
  void leavesOutWhatThePersonNoLongerReaches() {
    open(new WorkspaceId("w-gone"), "hash-gone");
    open(ID, "hash-legal");

    assertEquals(List.of(ID), await(list.execute(ANA, reachable())));
  }

  private List<WorkspaceAccess> reachable() {
    return List.of(WorkspaceAccess.administeredBy(ROOT, WORKSPACE));
  }

  private void open(WorkspaceId workspace, String hash) {
    ReceiptScope scope = new ReceiptScope(ANA.value(),
        new IdempotencyKey(KEY.key().value() + hash));
    await(recents.open(ANA, workspace, new NewReceipt(scope, hash, null)));
  }
}
