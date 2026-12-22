package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/** A decisão gravada na tarefa, com quem decidiu e quando. */
public record Decided(TaskDecision decision, Actor by, Instant at) {

  public Decided {
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(by, "by");
    Objects.requireNonNull(at, "at");
  }
}
