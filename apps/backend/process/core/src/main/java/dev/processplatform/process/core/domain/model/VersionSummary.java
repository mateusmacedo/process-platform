package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Semantics;

/**
 * O que a lista de versões mostra de cada uma, sem o grafo: o número, o resumo
 * do grafo, a revisão do rascunho que a originou, quem publicou, quando, se
 * está ativa e a semântica de execução com que foi publicada.
 */
public record VersionSummary(int number, GraphHash hash,
    DraftRevisionId sourceRevision, PersonId author, Instant publishedAt,
    VersionState state, Semantics semantics) {

  public VersionSummary {
    Objects.requireNonNull(hash, "hash");
    Objects.requireNonNull(sourceRevision, "sourceRevision");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(publishedAt, "publishedAt");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(semantics, "semantics");
    if (number < 1) {
      throw new IllegalArgumentException("a versão começa em 1: " + number);
    }
  }

  public boolean isActive() {
    return state == VersionState.ACTIVE;
  }
}
