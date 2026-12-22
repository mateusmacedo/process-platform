package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * Uma raia acrescentada, removida ou renomeada entre duas revisões;
 * {@code previousName} só existe na renomeada.
 */
public record LaneChange(String laneId, String name, RevisionChange change,
    String previousName) {

  public LaneChange {
    Objects.requireNonNull(laneId, "laneId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(change, "change");
  }
}
