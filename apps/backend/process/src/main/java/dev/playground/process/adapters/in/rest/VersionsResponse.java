package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.domain.model.VersionSummary;
import java.util.List;

/** As versões publicadas do processo, da mais nova para a mais antiga. */
public record VersionsResponse(List<VersionSummaryResponse> items) {

  static VersionsResponse of(List<VersionSummary> versions) {
    return new VersionsResponse(
        versions.stream().map(VersionSummaryResponse::of).toList());
  }
}
