package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mock
@ApplicationScoped
public class InMemoryMemberships implements Memberships {

  private final Map<Key, Membership> stored = new ConcurrentHashMap<>();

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
        (key, current) -> new Membership(membership.workspace(),
            membership.person(), membership.roles(),
            requireCurrentVersion(current, membership) + 1)));
  }

  @Override
  public Uni<Void> remove(Membership membership) {
    return Uni.createFrom().item(() -> {
      stored.compute(keyOf(membership), (key, current) -> {
        requireCurrentVersion(current, membership);
        return null;
      });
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
}
