package dev.playground.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.process.core.domain.model.StoredVersion;

/** Uma versão publicada: o resumo e o documento do editor exato dela. */
public record VersionResponse(int number, String hash, String sourceRevision,
    String author, String at, boolean active, JsonNode document) {

  static VersionResponse of(StoredVersion stored) {
    VersionSummaryResponse summary = VersionSummaryResponse
        .of(stored.summary());
    return new VersionResponse(summary.number(), summary.hash(),
        summary.sourceRevision(), summary.author(), summary.at(),
        summary.active(), ProcessDocuments.toJson(stored.document()));
  }
}
