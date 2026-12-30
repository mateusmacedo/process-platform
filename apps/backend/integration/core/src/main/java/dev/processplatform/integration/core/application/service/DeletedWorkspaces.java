package dev.processplatform.integration.core.application.service;

import java.util.Objects;

import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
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

  /** Só pela marca local, sem a consulta. */
  public Uni<Boolean> marked(WorkspaceId workspace) {
    return closures.isClosed(workspace);
  }

  public Uni<Boolean> contains(WorkspaceId workspace) {
    return marked(workspace)
        .flatMap(closed -> Boolean.TRUE.equals(closed)
            ? Uni.createFrom().item(true)
            : status.isDeleted(workspace));
  }
}
