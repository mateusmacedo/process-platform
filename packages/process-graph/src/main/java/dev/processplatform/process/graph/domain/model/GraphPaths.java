package dev.processplatform.process.graph.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Caminhadas pelo fluxo de um nível do grafo, como as do editor
 * ({@code validation-graph.ts}).
 */
public final class GraphPaths {

  private GraphPaths() {
  }

  /**
   * Para cada nó, os nós aonde o fluxo pode ir em seguida: o destino de cada
   * ligação que sai dele e as exceções presas a ele, que também desviam o
   * fluxo da tarefa.
   */
  public static Map<String, List<String>> next(Graph graph) {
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
  public static Map<String, List<String>> previous(
      Map<String, List<String>> next) {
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
  public static Set<String> walk(List<String> from,
      Map<String, List<String>> links) {
    return walk(from, links, null);
  }

  /**
   * Como {@link #walk(List, Map)}, mas a caminhada para em {@code stopAt} sem
   * seguir adiante; ele mesmo entra no resultado.
   */
  public static Set<String> walk(List<String> from,
      Map<String, List<String>> links,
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
  public static Set<String> reachingEnd(Graph graph) {
    List<String> ends = new ArrayList<>();
    for (Node node : graph.nodes()) {
      if (node.kind() == NodeKind.END) {
        ends.add(node.id());
      }
    }
    return walk(ends, previous(next(graph)));
  }

  /** O nó volta a ele mesmo seguindo o fluxo. */
  public static boolean isOnCycle(String nodeId,
      Map<String, List<String>> next) {
    Set<String> after = walk(next.getOrDefault(nodeId, List.of()), next);
    return after.contains(nodeId);
  }

  /**
   * Nós por onde o fluxo pode ter passado antes de chegar ao nó; o próprio nó
   * só entra quando está num ciclo.
   */
  public static Set<String> upstream(Graph graph, String nodeId) {
    Map<String, List<String>> previous = previous(next(graph));
    return walk(previous.getOrDefault(nodeId, List.of()), previous);
  }

  /**
   * Nós por onde o fluxo passou com certeza antes de chegar ao nó: a junção
   * paralela soma o que vem de cada entrada, as demais entradas só o que é comum
   * a todas, e o evento de borda não conta o bloco que o hospeda.
   */
  public static Set<String> alwaysBefore(Graph graph, String nodeId) {
    Map<String, List<String>> previous = previous(next(graph));
    Map<String, Set<String>> before = new HashMap<>();
    for (Node node : graph.nodes()) {
      if (previous.get(node.id()).isEmpty()) {
        before.put(node.id(), Set.of());
      }
    }
    int passesLeft = 2 * graph.nodes().size();
    boolean changed = true;
    while (changed && passesLeft > 0) {
      passesLeft--;
      changed = false;
      for (Node node : graph.nodes()) {
        Set<String> passed = passedBefore(node, previous.get(node.id()),
            before);
        if (passed != null && !passed.equals(before.put(node.id(), passed))) {
          changed = true;
        }
      }
    }
    return before.getOrDefault(nodeId, Set.of());
  }

  /** Nulo enquanto nenhuma entrada do nó é conhecida. */
  private static Set<String> passedBefore(Node node, List<String> sources,
      Map<String, Set<String>> before) {
    boolean joinsEveryPath = node.kind() == NodeKind.PARALLEL_JOIN;
    Set<String> passed = null;
    for (String source : sources) {
      Set<String> known = before.get(source);
      if (known != null) {
        Set<String> through = new HashSet<>(known);
        if (!source.equals(node.parentId())) {
          through.add(source);
        }
        if (passed == null) {
          passed = through;
        } else if (joinsEveryPath) {
          passed.addAll(through);
        } else {
          passed.retainAll(through);
        }
      }
    }
    if (passed == null) {
      return sources.isEmpty() ? before.get(node.id()) : null;
    }
    passed.remove(node.id());
    return passed;
  }
}
