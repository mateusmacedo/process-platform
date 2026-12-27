package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/** Uma ocorrência já gravada, com a execução que ela pediu ao quadro. */
public record RecordedStart(String occurrenceId, RunId run, Instant at) {

  public RecordedStart {
    Texts.require(occurrenceId, "a ocorrência");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(at, "at");
  }
}
