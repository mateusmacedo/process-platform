package dev.processplatform.integration.core.application.service;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import io.smallrye.mutiny.Uni;

/** As marcas de exclusão em memória: a primeira gravação vale. */
public final class InMemoryWorkspaceClosures implements WorkspaceClosures {

  private final Map<WorkspaceId, WorkspaceClosure> closures = new LinkedHashMap<>();

  public WorkspaceClosure stored(WorkspaceId workspace) {
    return closures.get(workspace);
  }

  public int size() {
    return closures.size();
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    closures.putIfAbsent(closure.workspace(), closure);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    return Uni.createFrom().item(closures.containsKey(workspace));
  }
}
