package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

public final class RenameWorkspace {

  public record Command(Actor actor, WorkspaceId workspace, String name,
      ExpectedRevision revision) {
  }

  private final ResolveGrants resolveGrants;
  private final Workspaces workspaces;
  private final Receipts receipts;

  public RenameWorkspace(ResolveGrants resolveGrants, Workspaces workspaces,
      Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<WorkspaceAccess>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> workspaceManager(command),
        receipt -> receipt.result(WorkspaceAccess.class),
        () -> resolveGrants.execute(command.actor(), command.workspace())
            .flatMap(grants -> rename(grants, command, keyed)));
  }

  private Uni<Grants> workspaceManager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireWorkspaceManagement);
  }

  private Uni<WorkspaceAccess> rename(Grants grants, Command command,
      KeyedCommand keyed) {
    Workspace renamed = grants.renamedWorkspace(command.name());
    command.revision().requireMatches(renamed.version(), "O espaço");
    WorkspaceAccess access = new WorkspaceAccess(
        renamed.savedAs(renamed.version() + 1), grants.held());
    return workspaces.save(renamed, keyed.receipt(access))
        .map(saved -> new WorkspaceAccess(saved, grants.held()));
  }
}
