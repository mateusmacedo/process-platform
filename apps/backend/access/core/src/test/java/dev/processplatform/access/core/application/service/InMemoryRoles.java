package dev.processplatform.access.core.application.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

class InMemoryRoles implements Roles {

  InMemoryReceipts receipts = new InMemoryReceipts();
  boolean staleOnNextWrite;
  private final Map<WorkspaceId, Map<RoleId, Role>> stored = new LinkedHashMap<>();

  @Override
  public Uni<List<Role>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> List.copyOf(of(workspace).values()));
  }

  public Uni<Role> save(WorkspaceId workspace, Role role) {
    return Uni.createFrom().item(() -> {
      Role current = of(workspace).get(role.id());
      long savedVersion = current == null ? 0 : current.version();
      if (role.version() != savedVersion) {
        throw AccessError.conflict("O papel mudou desde a leitura");
      }
      Role saved = new Role(role.id(), role.name(), role.permissions(),
          savedVersion + 1);
      of(workspace).put(saved.id(), saved);
      return saved;
    });
  }

  public Uni<Void> delete(WorkspaceId workspace, Role role) {
    return Uni.createFrom().voidItem().invoke(() -> {
      Role current = of(workspace).get(role.id());
      if (current == null || current.version() != role.version()) {
        throw AccessError.conflict("O papel mudou desde a leitura");
      }
      of(workspace).remove(role.id());
    });
  }

  private Map<RoleId, Role> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }

  @Override
  public Uni<Role> save(WorkspaceId workspace, Role role, NewReceipt receipt) {
    if (staleOnNextWrite) {
      staleOnNextWrite = false;
      return Uni.createFrom()
          .failure(AccessError.conflict("O papel mudou desde a leitura"));
    }
    return receipts.commit(receipt, save(workspace, role));
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Role role,
      NewReceipt receipt) {
    return receipts.commit(receipt, delete(workspace, role));
  }
}
