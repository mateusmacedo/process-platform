package dev.processplatform.task.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** A decisão gravada na tarefa, com quem decidiu e quando. */
public record Decided(TaskDecision decision, Actor by, Instant at,
    List<String> uncheckedFields) {

  public Decided {
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(by, "by");
    Objects.requireNonNull(at, "at");
    uncheckedFields = List.copyOf(uncheckedFields);
  }

  public Decided(TaskDecision decision, Actor by, Instant at) {
    this(decision, by, at, List.of());
  }
}
