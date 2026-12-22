package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Um nó do grafo: o id estável, o tipo, o título, a raia, a tarefa a que um
 * evento de exceção está preso e os campos de configuração.
 *
 * <p>
 * NOTE: {@code laneId} e {@code parentId} podem faltar ({@code null}). A
 * posição e o tamanho do bloco são apresentação e ficam fora do modelo.
 */
public record Node(String id, NodeKind kind, String label, String laneId,
    String parentId, NodeData data) {

  public Node {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(label, "label");
    Objects.requireNonNull(data, "data");
  }

  public static Node of(String id, NodeKind kind, String label) {
    return new Node(id, kind, label, null, null, NodeData.empty());
  }

  /** Nome do nó nas mensagens: o título ou, vazio, o rótulo do tipo. */
  public String name() {
    String title = Names.trim(label);
    return title.isEmpty() ? kind.label() : title;
  }

  public NodeType type() {
    return NodeTypes.of(kind);
  }

  public Node with(NodeField field, Object value) {
    return new Node(id, kind, label, laneId, parentId, data.with(field,
        value));
  }

  public Node withData(NodeData newData) {
    return new Node(id, kind, label, laneId, parentId, newData);
  }

  public Node inLane(String newLaneId) {
    return new Node(id, kind, label, newLaneId, parentId, data);
  }

  public Node attachedTo(String newParentId) {
    return new Node(id, kind, label, laneId, newParentId, data);
  }
}
