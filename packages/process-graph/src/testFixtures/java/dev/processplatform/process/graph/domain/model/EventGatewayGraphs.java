package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;

/**
 * Desenhos com a decisão por evento {@link #GATEWAY}: cada destino leva à
 * própria tarefa, {@code t-<id>}, e ao mesmo Fim.
 */
public final class EventGatewayGraphs {

  public static final String GATEWAY = "gw";

  private EventGatewayGraphs() {
  }

  /** O temporizador de uma hora: o prazo da corrida. */
  public static Node clock(String id) {
    return FlowEventGraphs.lasting(id, NodeKind.TIMER, "PT1H");
  }

  public static Node order(String id) {
    return MessageGraphs.waiting(id, "pedido");
  }

  public static Node cancelled(String id) {
    return MessageGraphs.waiting(id, "cancelado");
  }

  public static Node stop(String id) {
    return SignalGraphs.waiting(id, "parada");
  }

  /** O Início leva direto à decisão. */
  public static Graph racing(Node... targets) {
    return after(List.of(), List.of(link("s", GATEWAY)), targets);
  }

  /** As tarefas {@code a} e {@code b}, em paralelo, levam à mesma decisão. */
  public static Graph racingTwice(Node... targets) {
    return after(
        List.of(RunGraphs.split("fork", "b0", "b1"), RunGraphs.task("a"),
            RunGraphs.task("b")),
        List.of(link("s", "fork"), link("fork", "b0", "a"),
            link("fork", "b1", "b"),
            link("a", GATEWAY), link("b", GATEWAY)),
        targets);
  }

  /** A corrida no canvas do subprocesso {@code sp}, com a borda dada. */
  public static Graph racingInside(Node boundary, Node... targets) {
    return ErrorGraphs
        .guarded(RunGraphs.subprocess("sp", racing(targets)), boundary)
        .withDeclarations(StartGraphs.declarations());
  }

  private static Graph after(List<Node> before, List<Edge> path,
      Node... targets) {
    List<Node> nodes = new ArrayList<>(List.of(node("s", NodeKind.START)));
    nodes.addAll(before);
    nodes.add(node(GATEWAY, NodeKind.EVENT_GATEWAY));
    List<Edge> edges = new ArrayList<>(path);
    for (Node target : targets) {
      String task = "t-" + target.id();
      nodes.add(target);
      nodes.add(RunGraphs.task(task));
      edges.add(link(GATEWAY, target.id()));
      edges.add(link(target.id(), portOf(target), task));
      edges.add(link(task, "e"));
    }
    nodes.add(end("e"));
    return graph(nodes, edges).withDeclarations(StartGraphs.declarations());
  }

  private static String portOf(Node target) {
    return target.kind() == NodeKind.WAIT_EVENT
        ? Ports.RECEIVED
        : Ports.SINGLE_OUTPUT;
  }
}
