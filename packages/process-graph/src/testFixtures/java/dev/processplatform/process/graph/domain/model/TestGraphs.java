package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;

/** Montagem curta de grafos para os testes do núcleo e dos serviços. */
public final class TestGraphs {

  private TestGraphs() {
  }

  /** Nó cujo título é o próprio id. */
  public static Node node(String id, NodeKind kind) {
    return Node.of(id, kind, id);
  }

  public static Node end(String id) {
    return node(id, NodeKind.END).with(NodeField.OUTCOME, "completed");
  }

  public static Edge link(String source, String target) {
    return link(source, Ports.SINGLE_OUTPUT, target);
  }

  public static Edge link(String source, String port, String target) {
    return new Edge(source + "-" + port + "-" + target, source, port, target,
        Ports.INPUT, null);
  }

  public static Graph graph(List<Node> nodes, List<Edge> edges) {
    return Graph.of(nodes, edges);
  }

  public static List<Branch> branches(String... ids) {
    List<Branch> branches = new ArrayList<>();
    for (String id : ids) {
      branches.add(Branch.named(id, "Ramo " + id));
    }
    return branches;
  }

  /** O fluxo mínimo e válido: Início, o nó e o Fim, em sequência. */
  public static Graph around(Node middle) {
    return graph(
        List.of(node("s", NodeKind.START), middle, end("e")),
        List.of(link("s", middle.id()), link(middle.id(), "e")));
  }

  /** Um desenho com {@code levels} subprocessos, um dentro do outro. */
  public static Graph nested(int levels) {
    Graph graph = Graph.empty();
    for (int level = 0; level < levels; level++) {
      Node sub = node("p" + level, NodeKind.SUBPROCESS)
          .with(NodeField.PROCESS, graph);
      graph = Graph.of(List.of(sub), List.of());
    }
    return graph;
  }
}
