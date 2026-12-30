package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/** O aviso de que um workspace foi excluído. */
public record WorkspaceClosure(WorkspaceId workspace, String eventId,
    Instant closedAt) {

  public WorkspaceClosure {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(closedAt, "closedAt");
  }
}
