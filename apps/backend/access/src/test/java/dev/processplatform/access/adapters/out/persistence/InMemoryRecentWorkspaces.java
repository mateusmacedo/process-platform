package dev.processplatform.access.adapters.out.persistence;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RecentWorkspaceList;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.RecentWorkspaces;
import dev.processplatform.idempotency.NewReceipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;

@Mock
@ApplicationScoped
public class InMemoryRecentWorkspaces implements RecentWorkspaces {

  @Inject
  InMemoryReceipts receipts;

  private final Map<PersonId, RecentWorkspaceList> stored = new ConcurrentHashMap<>();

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

  public void reset() {
    stored.clear();
  }
}
