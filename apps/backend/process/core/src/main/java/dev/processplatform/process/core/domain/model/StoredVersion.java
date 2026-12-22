package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * Uma versão publicada com o grafo exato e o documento do editor da revisão de
 * origem, que é o objeto imutável do rascunho (ADR 0039).
 */
public record StoredVersion(ProcessVersion version,
    DraftRevisionId sourceRevision, String document) {

  public StoredVersion {
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(sourceRevision, "sourceRevision");
    Objects.requireNonNull(document, "document");
  }

  public VersionSummary summary() {
    return new VersionSummary(version.number(), version.hash(),
        sourceRevision, version.author(), version.publishedAt(),
        version.state(), version.semantics());
  }
}
