package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.application.service.ReadVersion;
import dev.processplatform.process.core.domain.model.OperationInUse;
import dev.processplatform.process.core.domain.model.StoredVersion;

/**
 * Uma versão publicada: o resumo, a semântica de execução, o nome atual do
 * processo, o documento do editor exato dela e, em cada bloco que chama um
 * serviço ou troca uma mensagem, a operação que vale.
 */
public record VersionResponse(int number, String hash, String sourceRevision,
    String author, String at, boolean active, int semantics,
    String processName, JsonNode document,
    List<OperationInUseResponse> operations) {

  static VersionResponse of(ReadVersion.Result read) {
    StoredVersion stored = read.version();
    VersionSummaryResponse summary = VersionSummaryResponse
        .of(stored.summary());
    return new VersionResponse(summary.number(), summary.hash(),
        summary.sourceRevision(), summary.author(), summary.at(),
        summary.active(), summary.semantics(), read.processName(),
        ProcessDocuments.toJson(stored.document()),
        OperationInUse.of(stored.version().graph()).stream()
            .map(OperationInUseResponse::of).toList());
  }
}
