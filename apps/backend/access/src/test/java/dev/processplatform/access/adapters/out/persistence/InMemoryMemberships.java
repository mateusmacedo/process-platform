package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.idempotency.NewReceipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@Mock
@ApplicationScoped
public class InMemoryMemberships implements Memberships {

  @Inject
  InMemoryReceipts receipts;

  private final Map<Key, Membership> stored = new ConcurrentHashMap<>();
  private final InMemoryGroups groups;

  InMemoryMemberships(InMemoryGroups groups) {
    this.groups = groups;
  }

  @Override
  public Uni<Membership> find(WorkspaceId workspace, PersonId person) {
    return Uni.createFrom().item(() -> stored.get(new Key(workspace, person)));
  }

  @Override
  public Uni<List<Membership>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> stored.values().stream()
        .filter(member -> member.workspace().equals(workspace)).toList());
  }

  @Override
  public Uni<List<Membership>> of(PersonId person) {
    return Uni.createFrom().item(() -> stored.values().stream()
        .filter(member -> member.person().equals(person)).toList());
  }

  @Override
  public Uni<Membership> save(Membership membership) {
    return Uni.createFrom().item(() -> stored.compute(keyOf(membership),
        (key, current) -> membership
            .savedAs(requireCurrentVersion(current, membership) + 1)));
  }

  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left) {
    return Uni.createFrom().item(() -> {
      stored.compute(keyOf(membership), (key, current) -> {
        requireCurrentVersion(current, membership);
        return null;
      });
      left.forEach(group -> groups.write(membership.workspace(), group));
      return null;
    });
  }

  private static long requireCurrentVersion(Membership current,
      Membership membership) {
    long savedVersion = current == null ? 0 : current.version();
    if (membership.version() != savedVersion) {
      throw AccessError.conflict("O membro mudou desde a leitura");
    }
    return savedVersion;
  }

  private static Key keyOf(Membership membership) {
    return new Key(membership.workspace(), membership.person());
  }

  private record Key(WorkspaceId workspace, PersonId person) {
  }

  @Override
  public Uni<Membership> save(Membership membership, NewReceipt receipt) {
    return receipts.commit(receipt, save(membership));
  }

  @Override
  public Uni<Void> remove(Membership membership, List<DirectoryGroup> left,
      NewReceipt receipt) {
    return receipts.commit(receipt, remove(membership, left));
  }
}
