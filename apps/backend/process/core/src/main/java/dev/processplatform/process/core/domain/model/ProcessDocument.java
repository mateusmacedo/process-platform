package dev.processplatform.process.core.domain.model;

import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O documento do editor inteiro, como o painel o grava (com a apresentação), e
 * o grafo que o serviço lê dele.
 *
 * <p>
 * NOTE: {@code json} é texto opaco para o núcleo: quem o lê e o escreve é o
 * adaptador do documento; o núcleo só o guarda e o devolve.
 */
public record ProcessDocument(Graph graph, String json) {

  public ProcessDocument {
    Objects.requireNonNull(graph, "graph");
    Objects.requireNonNull(json, "json");
  }
}
