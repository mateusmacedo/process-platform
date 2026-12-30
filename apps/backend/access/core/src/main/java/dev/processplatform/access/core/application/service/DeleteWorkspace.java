package dev.processplatform.access.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import dev.processplatform.idempotency.Receipts;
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
  private final Receipts receipts;

  public DeleteWorkspace(ResolveGrants resolveGrants, Workspaces workspaces,
      Clock clock, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Void>> execute(Command command, CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.runWithoutResponse(
        () -> resolveGrants.execute(command.actor(), command.workspace())
            .flatMap(grants -> workspaces.delete(grants.deletedWorkspace(),
                factOf(command), keyed.receipt(null)).replaceWithVoid()));
  }

  private WorkspaceDeleted factOf(Command command) {
    return new WorkspaceDeleted(command.workspace(), command.actor().person(),
        clock.instant(), command.correlationId());
  }
}
