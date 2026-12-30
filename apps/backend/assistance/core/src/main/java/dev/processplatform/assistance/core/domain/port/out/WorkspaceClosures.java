package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** A marca de workspace excluído (ADR 0046). */
public interface WorkspaceClosures {

  /** Repetir não muda nada: vale a primeira marca. */
  Uni<Void> markClosed(WorkspaceClosure closure);

  Uni<Boolean> isClosed(WorkspaceId workspace);
}
