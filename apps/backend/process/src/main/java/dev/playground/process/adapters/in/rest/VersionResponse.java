package dev.playground.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;
import dev.playground.process.core.application.service.ReadVersion;
import dev.playground.process.core.domain.model.StoredVersion;

/**
 * Uma versão publicada: o resumo, o nome atual do processo e o documento do
 * editor exato dela.
 */
public record VersionResponse(int number, String hash, String sourceRevision,
    String author, String at, boolean active, String processName,
    JsonNode document) {

  static VersionResponse of(ReadVersion.Result read) {
    StoredVersion stored = read.version();
    VersionSummaryResponse summary = VersionSummaryResponse
        .of(stored.summary());
    return new VersionResponse(summary.number(), summary.hash(),
        summary.sourceRevision(), summary.author(), summary.at(),
        summary.active(), read.processName(),
        ProcessDocuments.toJson(stored.document()));
  }
}
