package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Cada ramo de uma abertura com par precisa chegar à junção dela sem antes
 * encerrar o processo nem voltar à abertura; senão a junção espera para
 * sempre ({@code validation-pairs.ts}).
 */
final class PairRules {

  private PairRules() {
  }

  static List<ValidationIssue> of(Graph graph) {
    SplitPair.Lookup lookup = SplitPair.find(graph);
    List<ValidationIssue> issues = new ArrayList<>(lookup.issues());
    Map<String, List<String>> next = GraphPaths.next(graph);
    for (SplitPair pair : lookup.pairs()) {
      for (Branch branch : pair.split().data().branches()) {
        issues.addAll(branchIssues(graph, pair, next, branch));
      }
    }
    return issues;
  }

  /** Caminha pelo ramo até a junção e diz o que dá errado no caminho. */
  private static List<ValidationIssue> branchIssues(Graph graph,
      SplitPair pair, Map<String, List<String>> next, Branch branch) {
    Optional<Edge> first = pair.firstEdgeOf(graph, branch);
    if (first.isEmpty()) {
      return List.of();
    }
    Set<String> visited = GraphPaths.walk(List.of(first.get().target()), next,
        pair.join().id());
    List<ValidationIssue> issues = new ArrayList<>();
    if (visited.contains(pair.split().id())) {
      issues.add(branchIssue("loops-back", pair, branch,
          "volta à abertura antes de sincronizar"));
    }
    if (reachesEnd(graph, visited)) {
      issues.add(branchIssue("ends-early", pair, branch,
          "encerra o processo antes de " + pair.join().name()));
    }
    boolean explained = !issues.isEmpty();
    if (!explained && !visited.contains(pair.join().id())) {
      issues.add(branchIssue("misses-sync", pair, branch,
          "não chega a " + pair.join().name()));
    }
    return issues;
  }

  private static boolean reachesEnd(Graph graph, Set<String> visited) {
    for (Node node : graph.nodes()) {
      if (visited.contains(node.id()) && node.kind() == NodeKind.END) {
        return true;
      }
    }
    return false;
  }

  private static ValidationIssue branchIssue(String code, SplitPair pair,
      Branch branch, String text) {
    String message = pair.split().name() + ": o ramo \"" + branch.label()
        + "\" " + text + ".";
    return ValidationIssue
        .ofNodeItem(code, pair.split().id(), branch.id(), message)
        .about(NodeField.BRANCHES);
  }
}
