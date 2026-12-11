package dev.playground.process.core.domain.model;

import dev.playground.process.graph.domain.model.Graph;
import java.time.Instant;
import java.util.Objects;

/**
 * Uma versão publicada, imutável: o número sequencial no processo (a partir de
 * 1), o grafo exato, o resumo dele, a revisão do rascunho de origem, quem
 * publicou, quando e se ela está ativa. O motor lê o grafo dela.
 */
public record ProcessVersion(int number, Graph graph, GraphHash hash,
    long sourceRevision, PersonId author, Instant publishedAt,
    VersionState state) {

  public ProcessVersion {
    Objects.requireNonNull(graph, "graph");
    Objects.requireNonNull(hash, "hash");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(publishedAt, "publishedAt");
    Objects.requireNonNull(state, "state");
    if (number < 1) {
      throw new IllegalArgumentException("a versão começa em 1: " + number);
    }
    if (sourceRevision < 1) {
      throw new IllegalArgumentException(
          "a versão nasce de uma revisão do rascunho: " + sourceRevision);
    }
  }

  /** A versão nova, ativa, com o resumo calculado do grafo. */
  static ProcessVersion publish(int number, Graph graph, long sourceRevision,
      PersonId author, Instant at) {
    return new ProcessVersion(number, graph, GraphHash.of(graph),
        sourceRevision, author, at, VersionState.ACTIVE);
  }

  public boolean isActive() {
    return state == VersionState.ACTIVE;
  }

  /** A versão fora de novos inícios; desativar de novo não muda nada. */
  public ProcessVersion deactivate() {
    return new ProcessVersion(number, graph, hash, sourceRevision, author,
        publishedAt, VersionState.DEACTIVATED);
  }
}
