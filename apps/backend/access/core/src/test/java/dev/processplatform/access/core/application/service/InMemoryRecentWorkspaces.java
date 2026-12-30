package dev.processplatform.access.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RecentWorkspaceList;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.RecentWorkspaces;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

class InMemoryRecentWorkspaces implements RecentWorkspaces {

  InMemoryReceipts receipts;
  private final Map<PersonId, RecentWorkspaceList> stored = new HashMap<>();

  @Override
  public Uni<RecentWorkspaceList> of(PersonId person) {
    return Uni.createFrom().item(
        () -> stored.getOrDefault(person, RecentWorkspaceList.none()));
  }

  @Override
  public Uni<Void> open(PersonId person, WorkspaceId workspace,
      NewReceipt receipt) {
    Uni<Void> write = Uni.createFrom().item(() -> {
      stored.merge(person, RecentWorkspaceList.none().opened(workspace),
          (current, first) -> current.opened(workspace));
      return null;
    });
    return receipts.commit(receipt, write);
  }
}
