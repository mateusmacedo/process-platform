package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import dev.processplatform.process.core.domain.model.VersionSummary;

/** As versões publicadas do processo, da mais nova para a mais antiga. */
public record VersionsResponse(List<VersionSummaryResponse> items) {

  static VersionsResponse of(List<VersionSummary> versions) {
    return new VersionsResponse(
        versions.stream().map(VersionSummaryResponse::of).toList());
  }
}
