package dev.processplatform.access.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: a exclusão é lógica e sai numa gravação só ({@code workspaces.delete}),
 * com o fato {@link WorkspaceDeleted}, que o repositório grava junto para os
 * outros serviços saberem da exclusão (ADR 0046). {@code correlationId} é o
 * pedido que excluiu.
 */
public final class DeleteWorkspace {

  public record Command(Actor actor, WorkspaceId workspace,
      String correlationId) {
  }

  private final ResolveGrants resolveGrants;
  private final Workspaces workspaces;
  private final Clock clock;

  public DeleteWorkspace(ResolveGrants resolveGrants, Workspaces workspaces,
      Clock clock) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .flatMap(grants -> delete(grants, command));
  }

  private Uni<Void> delete(Grants grants, Command command) {
    WorkspaceDeleted fact = new WorkspaceDeleted(command.workspace(),
        command.actor().person(), clock.instant(), command.correlationId());
    return workspaces.delete(grants.deletedWorkspace(), fact)
        .replaceWithVoid();
  }
}
