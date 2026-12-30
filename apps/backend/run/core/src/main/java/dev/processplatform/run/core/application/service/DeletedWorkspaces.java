package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.run.core.domain.port.out.WorkspaceStatusQuery;
import io.smallrye.mutiny.Uni;

/** Se o workspace foi excluído: pela marca local e, sem ela, pela consulta. */
public final class DeletedWorkspaces {

  private final WorkspaceClosures closures;
  private final WorkspaceStatusQuery status;

  public DeletedWorkspaces(WorkspaceClosures closures,
      WorkspaceStatusQuery status) {
    this.closures = Objects.requireNonNull(closures, "closures");
    this.status = Objects.requireNonNull(status, "status");
  }

  /**
   * NOTE: não conhece exclusão nenhuma; mantém o comportamento de quem ainda usa
   * o construtor sem a conferência.
   */
  static DeletedWorkspaces none() {
    return new DeletedWorkspaces(new NoClosures(),
        workspace -> Uni.createFrom().item(false));
  }

  public Uni<Boolean> contains(WorkspaceId workspace) {
    return closures.isClosed(workspace)
        .flatMap(closed -> closed.booleanValue()
            ? Uni.createFrom().item(true)
            : status.isDeleted(workspace));
  }

  /** Falha com a recusa quando o workspace foi excluído. */
  Uni<Void> refuseDeleted(WorkspaceId workspace) {
    return contains(workspace).flatMap(deleted -> deleted.booleanValue()
        ? Uni.createFrom().failure(RunError.workspaceDeleted())
        : Uni.createFrom().voidItem());
  }

  private static final class NoClosures implements WorkspaceClosures {

    @Override
    public Uni<Void> record(WorkspaceClosure closure) {
      return Uni.createFrom().voidItem();
    }

    @Override
    public Uni<Boolean> isClosed(WorkspaceId workspace) {
      return Uni.createFrom().item(false);
    }
  }
}
