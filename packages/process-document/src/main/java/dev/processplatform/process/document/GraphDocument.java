package dev.processplatform.process.document;

import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Graph;

/**
 * O documento do editor do painel ({@code ProcessDocument}, versão 2) e o
 * {@link Graph} que o núcleo lê dele.
 *
 * <p>
 * NOTE: o modelo não guarda apresentação (posição, largura das raias, chave
 * que ele não conhece); por isso o documento lido vai junto, e
 * {@link #toJson(Graph)} escreve o grafo por cima dele, sem o editor perder o
 * desenho. Quem grava o rascunho ou a versão guarda o documento, e o grafo se
 * lê dele de novo.
 */
public record GraphDocument(Graph graph, ObjectNode document) {

  public GraphDocument {
    Objects.requireNonNull(graph, "graph");
    document = Objects.requireNonNull(document, "document").deepCopy();
  }

  /**
   * Lê o documento; estrutura quebrada ou campo com tipo errado recusa com
   * {@code invalid_input}.
   */
  public static GraphDocument read(JsonNode json) {
    Graph graph = DocumentReader.read(json);
    return new GraphDocument(graph, (ObjectNode) json);
  }

  /** O documento com {@code changed} no lugar do grafo lido. */
  public ObjectNode toJson(Graph changed) {
    return DocumentWriter.write(changed, document);
  }

  /** O documento de um grafo sem desenho de origem. */
  public static ObjectNode newDocument(Graph graph) {
    return DocumentWriter.write(graph, null);
  }
}
