package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.domain.model.VersionSummary;

/** O resumo de uma versão publicada, que não muda depois de publicada. */
public record VersionSummaryResponse(int number, String hash,
    String sourceRevision, String author, String at, boolean active) {

  static VersionSummaryResponse of(VersionSummary version) {
    return new VersionSummaryResponse(version.number(),
        version.hash().value(), version.sourceRevision().value(),
        version.author().value(), version.publishedAt().toString(),
        version.isActive());
  }
}
