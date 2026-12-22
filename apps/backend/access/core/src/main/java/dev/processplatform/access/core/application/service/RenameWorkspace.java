package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

public final class RenameWorkspace {

  public record Command(Actor actor, WorkspaceId workspace, String name) {
  }

  private final ResolveGrants resolveGrants;
  private final Workspaces workspaces;

  public RenameWorkspace(ResolveGrants resolveGrants, Workspaces workspaces) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
  }

  public Uni<WorkspaceAccess> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .flatMap(grants -> rename(grants, command.name()));
  }

  private Uni<WorkspaceAccess> rename(Grants grants, String name) {
    Workspace renamed = grants.renamedWorkspace(name);
    return workspaces.save(renamed)
        .map(saved -> new WorkspaceAccess(saved, grants.held()));
  }
}
