package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class InMemoryWorkspaces implements Workspaces {

  private final Map<WorkspaceId, Workspace> stored = new LinkedHashMap<>();
  private final InMemoryRoles roles;

  InMemoryWorkspaces(InMemoryRoles roles) {
    this.roles = roles;
  }

  @Override
  public Uni<Void> create(Workspace workspace, Role administrator) {
    return roles.save(workspace.id(), administrator)
        .invoke(saved -> stored.put(workspace.id(), workspace))
        .replaceWithVoid();
  }

  @Override
  public Uni<Workspace> find(WorkspaceId id) {
    return Uni.createFrom().item(() -> stored.get(id));
  }

  @Override
  public Uni<List<Workspace>> all() {
    return Uni.createFrom().item(() -> List.copyOf(stored.values()));
  }

  void forget(WorkspaceId id) {
    stored.remove(id);
  }
}
