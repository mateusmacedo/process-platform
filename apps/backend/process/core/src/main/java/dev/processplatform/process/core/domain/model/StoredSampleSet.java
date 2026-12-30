package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/** Um conjunto com os valores dele, no JSON que a simulação recebe. */
public record StoredSampleSet(SampleSet set, String content) {

  public StoredSampleSet {
    Objects.requireNonNull(set, "set");
    Objects.requireNonNull(content, "content");
  }
}
