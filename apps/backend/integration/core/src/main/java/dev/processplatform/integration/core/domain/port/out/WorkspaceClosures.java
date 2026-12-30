package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** A marca local dos workspaces excluídos. */
public interface WorkspaceClosures {

  /** Grava a marca; repetir não muda nada. */
  Uni<Void> markClosed(WorkspaceClosure closure);

  Uni<Boolean> isClosed(WorkspaceId workspace);
}
