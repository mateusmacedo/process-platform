package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/**
 * O que o pedido de parada fez, com quem parou quando ele foi gravado.
 */
public record StopReport(Suggestion suggestion, PersonId stoppedBy) {

  public StopReport {
    Objects.requireNonNull(suggestion, "suggestion");
  }

  public boolean stoppedByAnotherPerson() {
    return stoppedBy != null && !suggestion.belongsTo(stoppedBy);
  }
}
