package dev.processplatform.process.document;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Escreve o {@link Graph} no formato do documento do painel por cima do
 * documento de origem: o que o modelo guarda é reescrito, e o resto (posição,
 * largura das raias, chave desconhecida) fica como estava, achado pelo id de
 * cada nó, ligação, raia e item.
 *
 * <p>
 * NOTE: elemento sem par no documento de origem nasce com o mínimo do editor
 * (nó na posição 0,0, raia com a largura padrão); o que saiu do modelo sai do
 * documento.
 */
final class DocumentWriter {

  static final JsonNodeFactory JSON = JsonNodeFactory.instance;
  private static final int LANE_WIDTH = 256;
  private static final String LABEL = "label";
  private static final String DECLARATIONS = "declarations";

  private DocumentWriter() {
  }

  /** {@code source} é o documento de origem, ou {@code null}. */
  static ObjectNode write(Graph graph, JsonNode source) {
    ObjectNode document = copyOf(source);
    if (!document.has("version")) {
      document.put("version", DocumentReader.VERSION);
    }
    document.set("lanes", lanes(graph, document.get("lanes")));
    ObjectNode level = copyOf(document.get("graph"));
    writeLevel(graph, level);
    document.set("graph", level);
    writeDeclarations(graph.declarations(), document);
    return document;
  }

  private static void writeDeclarations(Declarations declarations,
      ObjectNode document) {
    if (declarations.isEmpty()) {
      document.remove(DECLARATIONS);
    } else {
      document.set(DECLARATIONS, DeclarationWriter.write(declarations,
          document.get(DECLARATIONS)));
    }
  }

  /** Reescreve os nós e as ligações do nível em {@code level}. */
  static void writeLevel(Graph graph, ObjectNode level) {
    Map<String, JsonNode> oldNodes = byId(level.get("nodes"));
    ArrayNode nodes = JSON.arrayNode();
    for (Node node : graph.nodes()) {
      nodes.add(node(node, oldNodes.get(node.id())));
    }
    Map<String, JsonNode> oldEdges = byId(level.get("edges"));
    ArrayNode edges = JSON.arrayNode();
    for (Edge edge : graph.edges()) {
      edges.add(edge(edge, oldEdges.get(edge.id())));
    }
    level.set("nodes", nodes);
    level.set("edges", edges);
  }

  /** Os itens do array com id em texto, pelo id; o primeiro de cada id vale. */
  static Map<String, JsonNode> byId(JsonNode items) {
    Map<String, JsonNode> found = new LinkedHashMap<>();
    if (items == null || !items.isArray()) {
      return found;
    }
    for (JsonNode item : items) {
      JsonNode id = item.get("id");
      if (id != null && id.isTextual()) {
        found.putIfAbsent(id.textValue(), item);
      }
    }
    return found;
  }

  /** Cópia do objeto de origem, ou um objeto novo quando não há. */
  static ObjectNode copyOf(JsonNode source) {
    return source != null && source.isObject()
        ? ((ObjectNode) source).deepCopy()
        : JSON.objectNode();
  }

  private static ArrayNode lanes(Graph graph, JsonNode source) {
    Map<String, JsonNode> old = byId(source);
    ArrayNode lanes = JSON.arrayNode();
    for (Lane lane : graph.lanes()) {
      JsonNode previous = old.get(lane.id());
      ObjectNode written = copyOf(previous);
      if (previous == null) {
        written.put("width", LANE_WIDTH);
      }
      written.put("id", lane.id());
      written.put("name", lane.name());
      lanes.add(written);
    }
    return lanes;
  }

  private static ObjectNode node(Node node, JsonNode source) {
    ObjectNode written = copyOf(source);
    if (source == null) {
      written.putObject("position").put("x", 0).put("y", 0);
    }
    written.put("id", node.id());
    writeType(written, node.kind());
    putOrRemove(written, "parentId", node.parentId());
    ObjectNode data = copyOf(written.get("data"));
    data.put(LABEL, node.label());
    putOrRemove(data, "laneId", node.laneId());
    for (NodeField field : NodeField.values()) {
      Object value = node.data().get(field);
      if (value == null) {
        data.remove(field.jsonName());
      } else {
        data.set(field.jsonName(),
            DocumentValueWriter.write(value, data.get(field.jsonName())));
      }
    }
    written.set("data", data);
    return written;
  }

  /**
   * O tipo gravado fica como estava quando já leva ao mesmo tipo (inclusive o
   * desconhecido, que conta como Etapa); senão, vira o nome do tipo.
   */
  private static void writeType(ObjectNode written, NodeKind kind) {
    JsonNode type = written.get("type");
    String text = type != null && type.isTextual() ? type.textValue() : null;
    if (NodeKind.of(text) != kind) {
      written.put("type", kind.value());
    }
  }

  private static ObjectNode edge(Edge edge, JsonNode source) {
    ObjectNode written = copyOf(source);
    written.put("id", edge.id());
    written.put("source", edge.source());
    written.put("target", edge.target());
    written.put("sourceHandle", edge.sourcePort());
    written.put("targetHandle", edge.targetPort());
    writeEdgeLabel(written, edge.label());
    return written;
  }

  private static void writeEdgeLabel(ObjectNode written, String label) {
    JsonNode current = written.get("data");
    if (label != null) {
      ObjectNode data = copyOf(current);
      data.put(LABEL, label);
      written.set("data", data);
      return;
    }
    if (current instanceof ObjectNode data) {
      data.remove(LABEL);
      if (data.isEmpty()) {
        written.remove("data");
      }
    }
  }

  static void putOrRemove(ObjectNode target, String name, String value) {
    if (value == null) {
      target.remove(name);
    } else {
      target.put(name, value);
    }
  }
}
