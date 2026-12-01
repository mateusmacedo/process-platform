package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Grants;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public final class CreateWorkspace {

  private final Workspaces workspaces;
  private final Supplier<WorkspaceId> newWorkspaceId;
  private final Supplier<RoleId> newRoleId;

  public CreateWorkspace(Workspaces workspaces,
      Supplier<WorkspaceId> newWorkspaceId, Supplier<RoleId> newRoleId) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.newWorkspaceId = Objects.requireNonNull(newWorkspaceId,
        "newWorkspaceId");
    this.newRoleId = Objects.requireNonNull(newRoleId, "newRoleId");
  }

  public Uni<WorkspaceAccess> execute(Actor actor, String name) {
    Objects.requireNonNull(actor, "actor");
    return Uni.createFrom().item(() -> founding(actor, name))
        .call(founding -> workspaces.create(founding.workspace(),
            founding.administrator()))
        .map(founding -> founding.accessOf(actor));
  }

  private Founding founding(Actor actor, String name) {
    actor.requirePlatformAdmin();
    return new Founding(new Workspace(newWorkspaceId.get(), name),
        Role.administrator(newRoleId.get()));
  }

  private record Founding(Workspace workspace, Role administrator) {

    WorkspaceAccess accessOf(Actor actor) {
      return WorkspaceAccess.of(Grants.of(workspace, List.of(administrator),
          actor, Optional.empty()));
    }
  }
}
