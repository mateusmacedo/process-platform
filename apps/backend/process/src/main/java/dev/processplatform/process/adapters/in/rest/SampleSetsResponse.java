package dev.processplatform.process.adapters.in.rest;

import java.util.List;
import dev.processplatform.process.core.domain.model.SampleSet;

/** Os conjuntos de exemplo do processo, por nome. */
public record SampleSetsResponse(List<SampleSetResponse> items) {

  static SampleSetsResponse of(List<SampleSet> sets) {
    return new SampleSetsResponse(
        sets.stream().map(SampleSetResponse::of).toList());
  }
}
