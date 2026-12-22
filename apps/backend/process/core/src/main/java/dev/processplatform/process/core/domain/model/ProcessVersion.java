package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;

/**
 * Uma versão publicada, imutável: o número sequencial no processo (a partir de
 * 1), o grafo exato, o resumo dele, a revisão do rascunho de origem, quem
 * publicou, quando, se ela está ativa e a semântica de execução com que foi
 * publicada (ADR 0043). O motor lê o grafo dela.
 */
public record ProcessVersion(int number, Graph graph, GraphHash hash,
    long sourceRevision, PersonId author, Instant publishedAt,
    VersionState state, Semantics semantics) {

  public ProcessVersion {
    Objects.requireNonNull(graph, "graph");
    Objects.requireNonNull(hash, "hash");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(publishedAt, "publishedAt");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(semantics, "semantics");
    if (number < 1) {
      throw new IllegalArgumentException("a versão começa em 1: " + number);
    }
    if (sourceRevision < 1) {
      throw new IllegalArgumentException(
          "a versão nasce de uma revisão do rascunho: " + sourceRevision);
    }
  }

  /**
   * A versão nova, ativa, com o resumo calculado do grafo e a semântica
   * corrente: a semântica é da publicação, e não do desenho.
   */
  static ProcessVersion publish(int number, Graph graph, long sourceRevision,
      PersonId author, Instant at) {
    return new ProcessVersion(number, graph, GraphHash.of(graph),
        sourceRevision, author, at, VersionState.ACTIVE, Semantics.CURRENT);
  }

  public boolean isActive() {
    return state == VersionState.ACTIVE;
  }

  /** A versão fora de novos inícios; desativar de novo não muda nada. */
  public ProcessVersion deactivate() {
    return new ProcessVersion(number, graph, hash, sourceRevision, author,
        publishedAt, VersionState.DEACTIVATED, semantics);
  }
}
