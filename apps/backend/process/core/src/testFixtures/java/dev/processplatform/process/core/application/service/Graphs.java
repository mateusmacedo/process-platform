package dev.processplatform.process.core.application.service;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;

/** Grafos pequenos para os testes dos casos de uso. */
public final class Graphs {

  private Graphs() {
  }

  /** Início, uma etapa e o Fim: publica sem erro. */
  public static Graph valid() {
    return Graph.of(
        List.of(start(),
            Node.of("t", NodeKind.TASK, "Etapa"), end("e")),
        List.of(link("s", "t"), link("t", "e")));
  }

  /** Só o Início, sem Fim: a publicação recusa. */
  public static Graph invalid() {
    return Graph.of(List.of(start()),
        List.of());
  }

  /** O {@link #valid()} com a etapa renomeada, para mudar o hash. */
  public static Graph renamed(String title) {
    return Graph.of(
        List.of(start(),
            Node.of("t", NodeKind.TASK, title), end("e")),
        List.of(link("s", "t"), link("t", "e")));
  }

  private static Node start() {
    return Node.of("s", NodeKind.START, "Início");
  }

  private static Node end(String id) {
    return Node.of(id, NodeKind.END, "Fim").with(NodeField.OUTCOME,
        "completed");
  }

  private static Edge link(String source, String target) {
    return new Edge(source + "-" + target, source, Ports.SINGLE_OUTPUT,
        target, Ports.INPUT, null);
  }
}
