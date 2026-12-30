package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.RecentWorkspaces;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/** Guarda o workspace que a pessoa acabou de abrir. */
public final class SaveRecentWorkspace {

  public record Command(Actor actor, WorkspaceId workspace) {
  }

  private final ResolveGrants resolveGrants;
  private final RecentWorkspaces recents;
  private final Receipts receipts;

  public SaveRecentWorkspace(ResolveGrants resolveGrants,
      RecentWorkspaces recents, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.recents = Objects.requireNonNull(recents, "recents");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Void>> execute(Command command, CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.runWithoutResponse(() -> reachable(command)
        .flatMap(grants -> recents.open(command.actor().person(),
            command.workspace(), keyed.receipt(null))));
  }

  // WHY: o workspace que a pessoa não alcança responde igual ao que não existe,
  // para a rota não revelar quais existem.
  private Uni<Grants> reachable(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .onFailure(SaveRecentWorkspace::outOfReach)
        .transform(failure -> AccessError.notFound("Workspace não encontrado"));
  }

  private static boolean outOfReach(Throwable failure) {
    return failure instanceof AccessError error
        && (error.code() == AccessError.Code.FORBIDDEN
            || error.code() == AccessError.Code.NOT_FOUND);
  }
}
