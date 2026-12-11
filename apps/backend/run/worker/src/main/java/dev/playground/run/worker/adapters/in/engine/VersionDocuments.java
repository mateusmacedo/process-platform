package dev.playground.run.worker.adapters.in.engine;

import java.util.List;

/**
 * O documento do editor da versão que a execução segue e os das versões que
 * os subprocessos dela chamam, até o limite de níveis. O documento
 * principal falta quando a versão não existe mais no workspace.
 */
public record VersionDocuments(String main, List<CalledVersion> called) {

  public VersionDocuments {
    called = List.copyOf(called);
  }

  /** Uma versão chamada por subprocesso, com o documento dela. */
  public record CalledVersion(String processId, int version,
      String document) {
  }

  public static VersionDocuments missing() {
    return new VersionDocuments(null, List.of());
  }
}
