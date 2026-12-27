package dev.processplatform.run.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;

/**
 * A versão publicada vista por quem a inicia por evento: o nome do processo,
 * se ela ainda aceita inícios, o desenho e a semântica dele.
 */
public record StartableProcess(String name, boolean active, Graph graph,
    Semantics semantics) {

  public StartableProcess {
    Texts.require(name, "o nome do processo");
    Objects.requireNonNull(graph, "graph");
    Objects.requireNonNull(semantics, "semantics");
  }
}
