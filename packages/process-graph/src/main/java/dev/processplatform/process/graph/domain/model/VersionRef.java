package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/** Uma versão publicada de um processo: o id do processo e o número. */
public record VersionRef(String definitionId, int version) {

  public VersionRef {
    Objects.requireNonNull(definitionId, "definitionId");
  }
}
