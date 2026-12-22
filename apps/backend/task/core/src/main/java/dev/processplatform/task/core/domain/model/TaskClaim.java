package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/** Quem assumiu a tarefa e quando. */
public record TaskClaim(PersonId person, Instant at) {

  public TaskClaim {
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(at, "at");
  }

  boolean isOf(PersonId someone) {
    return person.equals(someone);
  }
}
