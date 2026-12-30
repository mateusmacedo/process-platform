package dev.processplatform.process.adapters.in.rest;

import dev.processplatform.process.core.domain.model.SampleSet;

/** Um conjunto de exemplo sem os valores. */
public record SampleSetResponse(String sampleSetId, String name, String author,
    String updatedAt, String expiresAt, long revision) {

  static SampleSetResponse of(SampleSet set) {
    return new SampleSetResponse(set.id().value(), set.name(),
        set.author().value(), set.updatedAt().toString(),
        set.expiresAt().toString(), set.revision());
  }
}
