package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Regra sem equivalente no editor: dentro de um bloco paralelo (a abertura e
 * a sincronização que forma par com ela), uma ligação que sai de um ramo e
 * entra noutro ramo antes da sincronização é recusada, com o diagnóstico na
 * própria ligação.
 *
 * <p>
 * NOTE: a região de um ramo são os nós que ele alcança antes da
 * sincronização, sem passar pela abertura. Uma ligação salta quando chega a
 * um nó que mais de um ramo alcança, saindo de um nó alcançado por menos
 * ramos. Quando dois ramos se encontram num nó, o grafo sozinho não diz qual
 * das duas ligações é a intrusa, e as duas são apontadas; tirar a errada
 * resolve as duas.
 */
final class ParallelJumpRule {

  static final String CODE = "parallel-jump";

  private ParallelJumpRule() {
  }

  static List<ValidationIssue> of(Graph graph) {
    Map<String, List<String>> next = GraphPaths.next(graph);
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> flagged = new HashSet<>();
    for (SplitPair pair : SplitPair.find(graph).pairs()) {
      if (pair.split().kind() != NodeKind.PARALLEL_SPLIT) {
        continue;
      }
      Map<Branch, Set<String>> regions = regionsOf(graph, pair, next);
      for (Edge edge : graph.edges()) {
        Optional<ValidationIssue> jump = jumpOf(edge, pair, regions);
        if (jump.isPresent() && flagged.add(edge.id())) {
          issues.add(jump.get());
        }
      }
    }
    return issues;
  }

  private static Map<Branch, Set<String>> regionsOf(Graph graph,
      SplitPair pair, Map<String, List<String>> next) {
    Map<String, List<String>> bounded = new LinkedHashMap<>(next);
    bounded.put(pair.split().id(), List.of());
    Map<Branch, Set<String>> regions = new LinkedHashMap<>();
    for (Branch branch : pair.split().data().branches()) {
      Optional<Edge> first = pair.firstEdgeOf(graph, branch);
      if (first.isEmpty()) {
        continue;
      }
      Set<String> region = new HashSet<>(GraphPaths
          .walk(List.of(first.get().target()), bounded, pair.join().id()));
      region.remove(pair.join().id());
      region.remove(pair.split().id());
      regions.put(branch, region);
    }
    return regions;
  }

  private static Optional<ValidationIssue> jumpOf(Edge edge, SplitPair pair,
      Map<Branch, Set<String>> regions) {
    List<Branch> fromBranches = branchesReaching(edge.source(), regions);
    List<Branch> enteredBranches = branchesReaching(edge.target(), regions);
    enteredBranches.removeAll(fromBranches);
    if (fromBranches.isEmpty() || enteredBranches.isEmpty()) {
      return Optional.empty();
    }
    Branch from = fromBranches.get(0);
    Branch into = enteredBranches.get(0);
    String message = pair.split().name() + ": a conexão leva o ramo \""
        + from.label() + "\" para dentro do ramo \"" + into.label()
        + "\" antes de " + pair.join().name() + ".";
    return Optional.of(ValidationIssue.ofEdge(CODE, edge.id(), message));
  }

  private static List<Branch> branchesReaching(String nodeId,
      Map<Branch, Set<String>> regions) {
    List<Branch> branches = new ArrayList<>();
    for (Map.Entry<Branch, Set<String>> entry : regions.entrySet()) {
      if (entry.getValue().contains(nodeId)) {
        branches.add(entry.getKey());
      }
    }
    return branches;
  }
}
