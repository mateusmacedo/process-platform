package dev.processplatform.process.adapters.in.rest;

import dev.processplatform.process.core.domain.model.VersionSummary;

/**
 * O resumo de uma versão publicada, que não muda depois de publicada; a
 * semântica de execução com que ela foi publicada é 1 nas versões anteriores
 * ao atributo (ADR 0043).
 */
public record VersionSummaryResponse(int number, String hash,
    String sourceRevision, String author, String at, boolean active,
    int semantics) {

  static VersionSummaryResponse of(VersionSummary version) {
    return new VersionSummaryResponse(version.number(),
        version.hash().value(), version.sourceRevision().value(),
        version.author().value(), version.publishedAt().toString(),
        version.isActive(), version.semantics().number());
  }
}
