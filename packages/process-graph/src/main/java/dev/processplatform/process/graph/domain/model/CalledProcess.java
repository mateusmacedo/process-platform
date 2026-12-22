package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Versão publicada de outro processo que um subprocesso chama; o desenho dela
 * vai copiado no campo {@link NodeField#PROCESS} do próprio nó.
 */
public record CalledProcess(String definitionId, String name, int version) {

  public CalledProcess {
    Objects.requireNonNull(definitionId, "definitionId");
    Objects.requireNonNull(name, "name");
  }

  public VersionRef ref() {
    return new VersionRef(definitionId, version);
  }
}
