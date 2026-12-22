package dev.processplatform.access.core.application.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;

class InMemoryRoles implements Roles {

  private final Map<WorkspaceId, Map<RoleId, Role>> stored = new LinkedHashMap<>();

  @Override
  public Uni<List<Role>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> List.copyOf(of(workspace).values()));
  }

  @Override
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

  @Override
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
}
