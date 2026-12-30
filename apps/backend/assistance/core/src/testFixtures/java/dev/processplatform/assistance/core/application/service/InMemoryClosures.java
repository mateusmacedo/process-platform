package dev.processplatform.assistance.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;

/** As marcas de espaço excluído em memória: vale a primeira. */
public final class InMemoryClosures implements WorkspaceClosures {

  private final Map<WorkspaceId, WorkspaceClosure> closed = new HashMap<>();

  public WorkspaceClosure closure(WorkspaceId workspace) {
    return closed.get(workspace);
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    return Uni.createFrom().item(() -> {
      closed.putIfAbsent(closure.workspace(), closure);
      return null;
    });
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> closed.containsKey(workspace));
  }
}
