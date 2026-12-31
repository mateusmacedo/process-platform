package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.idempotency.NewReceipt;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@Mock
@ApplicationScoped
public class InMemoryRoles implements Roles {

  @Inject
  InMemoryReceipts receipts;

  private final Map<WorkspaceId, Map<RoleId, Role>> stored = new ConcurrentHashMap<>();
  private final AtomicReference<RuntimeException> nextFailure = new AtomicReference<>();

  @Override
  public Uni<List<Role>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> List.copyOf(of(workspace).values()));
  }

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

  public Uni<Void> delete(WorkspaceId workspace, Role role) {
    return Uni.createFrom().voidItem().invoke(() -> {
      Role current = of(workspace).get(role.id());
      if (current == null || current.version() != role.version()) {
        throw AccessError.preconditionFailed("O papel mudou desde a leitura");
      }
      if (!Objects.equals(current.assignmentMark(), role.assignmentMark())) {
        throw AccessError.roleInUse("O papel foi atribuído a um membro");
      }
      of(workspace).remove(role.id());
    });
  }

  void markAssigned(WorkspaceId workspace, RoleId role) {
    Role marked = of(workspace).computeIfPresent(role,
        (id, current) -> new Role(id, current.name(), current.permissions(),
            current.version(), UUID.randomUUID().toString()));
    if (marked == null) {
      throw AccessError.conflict("O papel foi excluído; leia de novo");
    }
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

  @Override
  public Uni<Role> save(WorkspaceId workspace, Role role, NewReceipt receipt) {
    return receipts.commit(receipt, save(workspace, role));
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Role role,
      NewReceipt receipt) {
    return receipts.commit(receipt, delete(workspace, role));
  }
}
