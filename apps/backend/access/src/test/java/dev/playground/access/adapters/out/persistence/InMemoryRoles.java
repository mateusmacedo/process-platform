package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Roles;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Mock
@ApplicationScoped
public class InMemoryRoles implements Roles {

  private final Map<WorkspaceId, Map<RoleId, Role>> stored = new ConcurrentHashMap<>();
  private final AtomicReference<RuntimeException> nextFailure = new AtomicReference<>();

  @Override
  public Uni<List<Role>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> List.copyOf(of(workspace).values()));
  }

  @Override
  public Uni<Role> save(WorkspaceId workspace, Role role) {
    return Uni.createFrom().item(() -> {
      RuntimeException failure = nextFailure.getAndSet(null);
      if (failure != null) {
        throw failure;
      }
      return of(workspace).compute(role.id(),
          (id, current) -> saved(current, role));
    });
  }

  public void failNextSave(RuntimeException failure) {
    nextFailure.set(failure);
  }

  private static Role saved(Role current, Role role) {
    long savedVersion = current == null ? 0 : current.version();
    if (role.version() != savedVersion) {
      throw AccessError.conflict("O papel mudou desde a leitura");
    }
    return new Role(role.id(), role.name(), role.permissions(),
        savedVersion + 1);
  }

  private Map<RoleId, Role> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace,
        key -> new ConcurrentHashMap<>());
  }
}
