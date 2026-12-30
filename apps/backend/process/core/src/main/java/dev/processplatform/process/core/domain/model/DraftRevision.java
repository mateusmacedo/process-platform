package dev.processplatform.process.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Uma gravação imutável do rascunho: o número sequencial (a partir de 1), quem
 * gravou, quando e o resumo do grafo gravado. O grafo em si fica no objeto da
 * revisão, guardado pelo adaptador.
 */
public record DraftRevision(DraftRevisionId id, long number, PersonId author,
    Instant savedAt, GraphHash graphHash, Long restoredFrom) {

  public DraftRevision {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(savedAt, "savedAt");
    Objects.requireNonNull(graphHash, "graphHash");
    if (number < 1) {
      throw new IllegalArgumentException(
          "a revisão do rascunho começa em 1: " + number);
    }
  }

  public DraftRevision(DraftRevisionId id, long number, PersonId author,
      Instant savedAt, GraphHash graphHash) {
    this(id, number, author, savedAt, graphHash, null);
  }

  /** A mesma revisão, marcada como a volta da revisão {@code source}. */
  public DraftRevision restoring(long source) {
    return new DraftRevision(id, number, author, savedAt, graphHash, source);
  }
}
