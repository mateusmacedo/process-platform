package dev.processplatform.process.core.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Caminhadas pelo fluxo de um nível do grafo, como as do editor
 * ({@code validation-graph.ts}).
 */
final class GraphPaths {

  private GraphPaths() {
  }

  /**
   * Para cada nó, os nós aonde o fluxo pode ir em seguida: o destino de cada
   * ligação que sai dele e as exceções presas a ele, que também desviam o
   * fluxo da tarefa.
   */
  static Map<String, List<String>> next(Graph graph) {
    Map<String, List<String>> next = new LinkedHashMap<>();
    for (Node node : graph.nodes()) {
      next.put(node.id(), new ArrayList<>());
    }
    for (Edge edge : graph.edges()) {
      List<String> targets = next.get(edge.source());
      if (targets != null) {
        targets.add(edge.target());
      }
    }
    for (Node node : graph.nodes()) {
      List<String> attached = node.parentId() == null
          ? null
          : next.get(node.parentId());
      if (attached != null) {
        attached.add(node.id());
      }
    }
    return next;
  }

  /** O mesmo mapa no sentido contrário: de onde se chega a cada nó. */
  static Map<String, List<String>> previous(Map<String, List<String>> next) {
    Map<String, List<String>> previous = new LinkedHashMap<>();
    for (String id : next.keySet()) {
      previous.put(id, new ArrayList<>());
    }
    for (Map.Entry<String, List<String>> entry : next.entrySet()) {
      for (String target : entry.getValue()) {
        List<String> sources = previous.get(target);
        if (sources != null) {
          sources.add(entry.getKey());
        }
      }
    }
    return previous;
  }

  /** Todos os nós alcançados a partir de {@code from}, inclusive eles. */
  static Set<String> walk(List<String> from, Map<String, List<String>> links) {
    return walk(from, links, null);
  }

  /**
   * Como {@link #walk(List, Map)}, mas a caminhada para em {@code stopAt} sem
   * seguir adiante; ele mesmo entra no resultado.
   */
  static Set<String> walk(List<String> from, Map<String, List<String>> links,
      String stopAt) {
    Set<String> visited = new HashSet<>();
    Deque<String> pending = new ArrayDeque<>(from);
    while (!pending.isEmpty()) {
      String current = pending.pop();
      if (visited.add(current) && !current.equals(stopAt)) {
        for (String following : links.getOrDefault(current, List.of())) {
          pending.push(following);
        }
      }
    }
    return visited;
  }

  /** Nós dos quais algum caminho chega a um Fim. */
  static Set<String> reachingEnd(Graph graph) {
    List<String> ends = new ArrayList<>();
    for (Node node : graph.nodes()) {
      if (node.kind() == NodeKind.END) {
        ends.add(node.id());
      }
    }
    return walk(ends, previous(next(graph)));
  }

  /** O nó volta a ele mesmo seguindo o fluxo. */
  static boolean isOnCycle(String nodeId, Map<String, List<String>> next) {
    Set<String> after = walk(next.getOrDefault(nodeId, List.of()), next);
    return after.contains(nodeId);
  }

  /**
   * Nós por onde o fluxo pode ter passado antes de chegar ao nó; o próprio nó
   * só entra quando está num ciclo.
   */
  static Set<String> upstream(Graph graph, String nodeId) {
    Map<String, List<String>> previous = previous(next(graph));
    return walk(previous.getOrDefault(nodeId, List.of()), previous);
  }
}
