package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * O que mudou entre duas revisões do desenho, pelo id estável de cada nó,
 * ligação e raia.
 *
 * <p>
 * WHY: posição e largura não entram, porque arrumar o desenho não muda o
 * processo (o modelo nem as guarda); a troca de raia conta, porque muda o
 * responsável. Uma ligação sem porta e a mesma ligação com a porta padrão são
 * iguais.
 */
public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,
    List<LaneChange> lanes) {

  public RevisionDiff {
    nodes = List.copyOf(nodes);
    edges = List.copyOf(edges);
    lanes = List.copyOf(lanes);
  }

  /** {@code before} é a revisão mais antiga; {@code after}, a mais nova. */
  public static RevisionDiff between(Graph before, Graph after) {
    return new RevisionDiff(nodeChanges(before, after),
        edgeChanges(before, after), laneChanges(before, after));
  }

  /** As duas revisões têm o mesmo processo. */
  public boolean isEmpty() {
    return nodes.isEmpty() && edges.isEmpty() && lanes.isEmpty();
  }

  private static List<NodeChange> nodeChanges(Graph before, Graph after) {
    Map<String, Node> old = byId(before.nodes());
    Set<String> current = new LinkedHashSet<>();
    List<NodeChange> changes = new ArrayList<>();
    for (Node node : after.nodes()) {
      current.add(node.id());
      Node previous = old.get(node.id());
      if (previous == null) {
        changes.add(NodeChange.of(node, RevisionChange.ADDED, List.of()));
        continue;
      }
      List<String> fields = changedFields(previous, node);
      if (!fields.isEmpty()) {
        changes.add(NodeChange.of(node, RevisionChange.CHANGED, fields));
      }
    }
    for (Node node : before.nodes()) {
      if (!current.contains(node.id())) {
        changes.add(NodeChange.of(node, RevisionChange.REMOVED, List.of()));
      }
    }
    return changes;
  }

  /** O que mudou no nó, pelo nome em PT-BR, sem repetição. */
  private static List<String> changedFields(Node before, Node after) {
    Set<String> fields = new LinkedHashSet<>();
    if (before.kind() != after.kind()) {
      fields.add("tipo");
    }
    if (!Objects.equals(before.parentId(), after.parentId())) {
      fields.add("etapa a que está presa");
    }
    if (!before.label().equals(after.label())) {
      fields.add("título");
    }
    if (!Objects.equals(before.laneId(), after.laneId())) {
      fields.add("raia");
    }
    for (NodeField field : NodeField.values()) {
      Object was = before.data().get(field);
      Object is = after.data().get(field);
      if (!Objects.equals(was, is)) {
        fields.add(field.changeText());
      }
    }
    return new ArrayList<>(fields);
  }

  private static List<EdgeChange> edgeChanges(Graph before, Graph after) {
    Map<String, Edge> old = new HashMap<>();
    for (Edge edge : before.edges()) {
      old.put(edge.id(), edge);
    }
    Set<String> current = new LinkedHashSet<>();
    List<EdgeChange> changes = new ArrayList<>();
    for (Edge edge : after.edges()) {
      current.add(edge.id());
      Edge previous = old.get(edge.id());
      if (previous == null) {
        changes.add(edgeChange(edge, after, RevisionChange.ADDED));
      } else if (!sameShape(previous, edge)) {
        changes.add(edgeChange(edge, after, RevisionChange.CHANGED));
      }
    }
    for (Edge edge : before.edges()) {
      if (!current.contains(edge.id())) {
        changes.add(edgeChange(edge, before, RevisionChange.REMOVED));
      }
    }
    return changes;
  }

  private static boolean sameShape(Edge before, Edge after) {
    return before.source().equals(after.source())
        && before.target().equals(after.target())
        && before.outputPort().equals(after.outputPort())
        && before.inputPort().equals(after.inputPort())
        && Objects.equals(before.label(), after.label());
  }

  private static EdgeChange edgeChange(Edge edge, Graph graph,
      RevisionChange change) {
    String base = "Conexão de " + nameIn(graph, edge.source()) + " para "
        + nameIn(graph, edge.target());
    String label = edge.label() == null ? "" : Names.trim(edge.label());
    String description = label.isEmpty() ? base : base + ", " + label;
    return new EdgeChange(edge.id(), description, change);
  }

  private static String nameIn(Graph graph, String nodeId) {
    return graph.node(nodeId).map(Node::name).orElse(nodeId);
  }

  private static List<LaneChange> laneChanges(Graph before, Graph after) {
    Map<String, Lane> old = new HashMap<>();
    for (Lane lane : before.lanes()) {
      old.put(lane.id(), lane);
    }
    Set<String> current = new LinkedHashSet<>();
    List<LaneChange> changes = new ArrayList<>();
    for (Lane lane : after.lanes()) {
      current.add(lane.id());
      Lane previous = old.get(lane.id());
      if (previous == null) {
        changes.add(new LaneChange(lane.id(), lane.name(),
            RevisionChange.ADDED, null));
      } else if (!previous.name().equals(lane.name())) {
        changes.add(new LaneChange(lane.id(), lane.name(),
            RevisionChange.CHANGED, previous.name()));
      }
    }
    for (Lane lane : before.lanes()) {
      if (!current.contains(lane.id())) {
        changes.add(new LaneChange(lane.id(), lane.name(),
            RevisionChange.REMOVED, null));
      }
    }
    return changes;
  }

  private static Map<String, Node> byId(List<Node> nodes) {
    Map<String, Node> found = new HashMap<>();
    for (Node node : nodes) {
      found.put(node.id(), node);
    }
    return found;
  }
}
