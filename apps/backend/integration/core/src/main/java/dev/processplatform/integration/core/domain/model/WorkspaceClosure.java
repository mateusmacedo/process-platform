package dev.processplatform.integration.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A exclusão de um workspace, como o fato {@code workspace.deleted.v1} a
 * informa. Ela é terminal (ADR 0046).
 */
public record WorkspaceClosure(WorkspaceId workspace, PersonId deletedBy,
    String eventId, Instant closedAt) {

  public WorkspaceClosure {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(deletedBy, "deletedBy");
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(closedAt, "closedAt");
  }
}
