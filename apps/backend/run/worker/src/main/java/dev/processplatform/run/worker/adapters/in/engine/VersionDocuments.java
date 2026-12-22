package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

/**
 * O documento do editor da versão que a execução segue, os das versões que
 * os subprocessos dela chamam, até o limite de níveis, e a semântica com que
 * a versão foi publicada. O documento principal falta quando a versão não
 * existe mais no workspace.
 *
 * <p>
 * NOTE: {@code semantics} falta ({@code null}) no histórico gravado antes
 * dela e na versão publicada antes do atributo; nos dois casos a execução
 * segue a primeira semântica (ADR 0043).
 */
public record VersionDocuments(String main, List<CalledVersion> called,
    Integer semantics) {

  public VersionDocuments {
    called = List.copyOf(called);
  }

  /** Uma versão chamada por subprocesso, com o documento dela. */
  public record CalledVersion(String processId, int version,
      String document) {
  }

  public static VersionDocuments missing() {
    return new VersionDocuments(null, List.of(), null);
  }
}
