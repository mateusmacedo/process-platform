package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.application.service.ReadVersion;
import dev.processplatform.process.core.domain.model.StoredVersion;

/**
 * Uma versão publicada: o resumo, a semântica de execução, o nome atual do
 * processo e o documento do editor exato dela.
 */
public record VersionResponse(int number, String hash, String sourceRevision,
    String author, String at, boolean active, int semantics,
    String processName, JsonNode document) {

  static VersionResponse of(ReadVersion.Result read) {
    StoredVersion stored = read.version();
    VersionSummaryResponse summary = VersionSummaryResponse
        .of(stored.summary());
    return new VersionResponse(summary.number(), summary.hash(),
        summary.sourceRevision(), summary.author(), summary.at(),
        summary.active(), summary.semantics(), read.processName(),
        ProcessDocuments.toJson(stored.document()));
  }
}
