package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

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
