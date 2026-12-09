package dev.playground.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;

/** Montagem curta de grafos e leitura de issues para os testes do núcleo. */
final class TestGraphs {

  private TestGraphs() {
  }

  /** Nó cujo título é o próprio id. */
  static Node node(String id, NodeKind kind) {
    return Node.of(id, kind, id);
  }

  static Node end(String id) {
    return node(id, NodeKind.END).with(NodeField.OUTCOME, "completed");
  }

  static Edge link(String source, String target) {
    return link(source, Ports.SINGLE_OUTPUT, target);
  }

  static Edge link(String source, String port, String target) {
    return new Edge(source + "-" + port + "-" + target, source, port, target,
        Ports.INPUT, null);
  }

  static Graph graph(List<Node> nodes, List<Edge> edges) {
    return Graph.of(nodes, edges);
  }

  static List<Branch> branches(String... ids) {
    List<Branch> branches = new ArrayList<>();
    for (String id : ids) {
      branches.add(Branch.named(id, "Ramo " + id));
    }
    return branches;
  }

  static List<String> keys(List<ValidationIssue> issues) {
    List<String> keys = new ArrayList<>();
    for (ValidationIssue issue : issues) {
      keys.add(issue.key());
    }
    return keys;
  }

  static ValidationIssue issue(List<ValidationIssue> issues, String key) {
    for (ValidationIssue issue : issues) {
      if (issue.key().equals(key)) {
        return issue;
      }
    }
    return fail("sem a issue " + key + " em " + keys(issues));
  }

  /** O fluxo mínimo e válido: Início, o nó e o Fim, em sequência. */
  static Graph around(Node middle) {
    return graph(
        List.of(node("s", NodeKind.START), middle, end("e")),
        List.of(link("s", middle.id()), link(middle.id(), "e")));
  }
}
