package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Lê o documento do editor do painel ({@code ProcessDocument}, versão 2) para
 * o {@link Graph} do núcleo.
 *
 * <p>
 * NOTE: estrutura quebrada e campo conhecido com tipo errado recusam com
 * {@code invalid_input}, dizendo o trecho; valor no tipo certo mas fora da
 * regra (duração zero, agendamento incompleto) passa, e a validação do grafo
 * o aponta. O que o modelo não usa (posição, largura, chave desconhecida) não
 * é lido aqui: o {@link DocumentWriter} o preserva a partir do documento.
 */
final class DocumentReader {

  static final int VERSION = 2;
  private static final String LABEL = "label";

  private DocumentReader() {
  }

  static Graph read(JsonNode json) {
    DocumentPath root = DocumentPath.ROOT;
    JsonNode document = root.object(json);
    DocumentPath version = root.member("version");
    if (version.integer(document.get("version")) != VERSION) {
      throw version.refusal();
    }
    List<Lane> lanes = lanes(document.get("lanes"), root.member("lanes"));
    DocumentPath graphPath = root.member("graph");
    return level(graphPath.object(document.get("graph")), graphPath)
        .withLanes(lanes)
        .withDeclarations(DeclarationReader.read(document.get("declarations"),
            root.member("declarations")));
  }

  /** Um nível do desenho: o principal ou o canvas interno de um subprocesso. */
  static Graph level(JsonNode json, DocumentPath path) {
    DocumentPath nodesPath = path.member("nodes");
    DocumentPath edgesPath = path.member("edges");
    JsonNode nodesJson = nodesPath.array(json.get("nodes"));
    JsonNode edgesJson = edgesPath.array(json.get("edges"));
    List<Node> nodes = new ArrayList<>();
    for (int index = 0; index < nodesJson.size(); index++) {
      nodes.add(node(nodesJson.get(index), nodesPath.item(index)));
    }
    List<Edge> edges = new ArrayList<>();
    for (int index = 0; index < edgesJson.size(); index++) {
      edges.add(edge(edgesJson.get(index), edgesPath.item(index)));
    }
    return Graph.of(nodes, edges);
  }

  private static List<Lane> lanes(JsonNode json, DocumentPath path) {
    JsonNode items = path.array(json);
    List<Lane> lanes = new ArrayList<>();
    for (int index = 0; index < items.size(); index++) {
      DocumentPath at = path.item(index);
      JsonNode lane = at.object(items.get(index));
      lanes.add(new Lane(at.member("id").text(lane.get("id")),
          at.member("name").text(lane.get("name"))));
    }
    return lanes;
  }

  private static Node node(JsonNode json, DocumentPath path) {
    JsonNode node = path.object(json);
    String id = path.member("id").text(node.get("id"));
    DocumentPath dataPath = path.member("data");
    JsonNode data = dataPath.object(node.get("data"));
    String label = dataPath.member(LABEL).text(data.get(LABEL));
    String laneId = dataPath.member("laneId").optionalText(data.get("laneId"));
    return new Node(id, NodeKind.of(textOrNull(node.get("type"))), label,
        laneId, textOrNull(node.get("parentId")), nodeData(data, dataPath));
  }

  private static NodeData nodeData(JsonNode data, DocumentPath path) {
    Map<NodeField, Object> values = new EnumMap<>(NodeField.class);
    for (Map.Entry<String, JsonNode> entry : data.properties()) {
      Optional<NodeField> field = NodeField.fromJsonName(entry.getKey());
      boolean known = field.isPresent();
      if (known && !DocumentPath.isAbsent(entry.getValue())) {
        values.put(field.get(), DocumentValues.read(field.get(),
            entry.getValue(), path.member(entry.getKey())));
      }
    }
    return new NodeData(values);
  }

  /** As portas que não são texto contam como ausentes, como no editor. */
  private static Edge edge(JsonNode json, DocumentPath path) {
    JsonNode edge = path.object(json);
    String id = path.member("id").text(edge.get("id"));
    String source = path.member("source").text(edge.get("source"));
    String target = path.member("target").text(edge.get("target"));
    JsonNode data = edge.get("data");
    String label = data != null && data.isObject()
        ? textOrNull(data.get(LABEL))
        : null;
    return new Edge(id, source, textOrNull(edge.get("sourceHandle")), target,
        textOrNull(edge.get("targetHandle")), label);
  }

  private static String textOrNull(JsonNode node) {
    return node != null && node.isTextual() ? node.textValue() : null;
  }
}
