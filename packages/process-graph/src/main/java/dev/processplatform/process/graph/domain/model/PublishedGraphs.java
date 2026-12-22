package dev.processplatform.process.graph.domain.model;

import java.util.Map;
import java.util.Optional;

/**
 * Os grafos das versões publicadas que os subprocessos de um desenho chamam,
 * já lidos por quem valida: a validação fica pura, e quem faz a leitura é o
 * caso de uso, a partir de {@link SubprocessCalls#calledIn(Graph)}.
 */
@FunctionalInterface
public interface PublishedGraphs {

  /** O grafo principal da versão, ou vazio quando ela não existe. */
  Optional<Graph> find(VersionRef version);

  static PublishedGraphs none() {
    return version -> Optional.empty();
  }

  static PublishedGraphs of(Map<VersionRef, Graph> graphs) {
    Map<VersionRef, Graph> copy = Map.copyOf(graphs);
    return version -> Optional.ofNullable(copy.get(version));
  }
}
