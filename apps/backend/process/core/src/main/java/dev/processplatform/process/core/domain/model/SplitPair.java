package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Uma abertura e a junção (ou sincronização) que aponta para ela pelo
 * {@link NodeField#PAIR_ID}.
 */
record SplitPair(Node split, Node join) {

  /** Os pares do nível e os problemas das junções que não formam par. */
  record Lookup(List<SplitPair> pairs, List<ValidationIssue> issues) {
  }

  /**
   * Liga cada junção à abertura que ela aponta, acusando referência ausente,
   * errada ou repetida ({@code validation-pairs.ts}).
   */
  static Lookup find(Graph graph) {
    List<SplitPair> pairs = new ArrayList<>();
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> claimed = new HashSet<>();
    for (Node join : graph.nodes()) {
      Optional<NodeKind> expected = join.type().pairedSplit();
      if (expected.isEmpty()) {
        continue;
      }
      String pairId = join.data().text(NodeField.PAIR_ID);
      Optional<Node> split = pairId == null
          ? Optional.empty()
          : graph.node(pairId);
      if (pairId == null) {
        issues.add(pairIssue("missing-pair", join,
            join.name() + " não indica a abertura correspondente."));
      } else if (split.isEmpty() || split.get().kind() != expected.get()) {
        issues.add(pairIssue("invalid-pair", join, join.name()
            + " aponta uma abertura que não existe mais ou é de outro tipo."));
      } else if (claimed.contains(split.get().id())) {
        issues.add(pairIssue("duplicate-pair", join, split.get().name()
            + " já está associada a outra sincronização."));
      } else {
        claimed.add(split.get().id());
        pairs.add(new SplitPair(split.get(), join));
      }
    }
    return new Lookup(pairs, issues);
  }

  /** A ligação que sai do ramo, a primeira na ordem do documento. */
  Optional<Edge> firstEdgeOf(Graph graph, Branch branch) {
    for (Edge edge : graph.edges()) {
      if (edge.source().equals(split.id())
          && edge.outputPort().equals(branch.id())) {
        return Optional.of(edge);
      }
    }
    return Optional.empty();
  }

  private static ValidationIssue pairIssue(String code, Node join,
      String message) {
    return ValidationIssue.ofNode(code, join.id(), message)
        .about(NodeField.PAIR_ID);
  }
}
