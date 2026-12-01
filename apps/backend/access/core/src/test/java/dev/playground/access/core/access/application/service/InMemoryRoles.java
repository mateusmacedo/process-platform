package dev.playground.access.core.access.application.service;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

  private Map<RoleId, Role> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
