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
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

public final class CreateWorkspace {

  private final Workspaces workspaces;
  private final Supplier<WorkspaceId> newWorkspaceId;
  private final Supplier<RoleId> newRoleId;
  private final Receipts receipts;

  public CreateWorkspace(Workspaces workspaces,
      Supplier<WorkspaceId> newWorkspaceId, Supplier<RoleId> newRoleId,
      Receipts receipts) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.newWorkspaceId = Objects.requireNonNull(newWorkspaceId,
        "newWorkspaceId");
    this.newRoleId = Objects.requireNonNull(newRoleId, "newRoleId");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<WorkspaceAccess>> execute(Actor actor, String name,
      CommandKey key) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, actor, key);
    return keyed.run(KeyedCommand.platformAdministration(actor),
        receipt -> receipt.result(WorkspaceAccess.class),
        () -> Uni.createFrom().item(() -> founding(actor, name))
            .flatMap(founding -> found(founding, actor, keyed)));
  }

  private Uni<WorkspaceAccess> found(Founding founding, Actor actor,
      KeyedCommand keyed) {
    WorkspaceAccess access = founding.accessOf(actor);
    return workspaces.create(founding.workspace(), founding.administrator(),
        keyed.receipt(access)).replaceWith(access);
  }

  private Founding founding(Actor actor, String name) {
    actor.requirePlatformAdmin();
    return new Founding(new Workspace(newWorkspaceId.get(), name),
        Role.administrator(newRoleId.get()));
  }

  private record Founding(Workspace workspace, Role administrator) {

    WorkspaceAccess accessOf(Actor actor) {
      Workspace saved = workspace.savedAs(workspace.version() + 1);
      return WorkspaceAccess.of(Grants.of(saved, List.of(administrator), actor,
          Optional.empty()));
    }
  }
}
