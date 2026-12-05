package dev.playground.board.core.domain.model;

import java.util.Objects;

/**
 * Onde, em quê, por quem e quando um fato aconteceu; o instante vai como texto
 * ISO-8601.
 */
public record Occurrence(String workspaceId, String aggregateId, String actor,
    String occurredAt) {

  public Occurrence {
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(aggregateId, "aggregateId");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(occurredAt, "occurredAt");
  }
}
