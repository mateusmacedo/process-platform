package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Os Inícios dos testes; a definição de cada um tem o id {@code def-<id>}. */
public final class StartGraphs {

  private StartGraphs() {
  }

  public static Node plain(String id) {
    return node(id, NodeKind.START);
  }

  /** O Início disparado pela mensagem de {@link MessageGraphs}. */
  public static Node byMessage(String id, String messageId) {
    return MessageGraphs.defining(plain(id), messageId);
  }

  /** O Início disparado pelo sinal de {@link SignalGraphs}. */
  public static Node bySignal(String id, String signalId) {
    return SignalGraphs.defining(plain(id), signalId);
  }

  public static Node byCycle(String id, String cycle) {
    return FlowEventGraphs.cycling(id, NodeKind.START, cycle);
  }

  /** O começo pelo Início sem gatilho dado. */
  public static StartPoint at(String start) {
    return new StartPoint.Plain(start);
  }

  /** O começo pelo evento do Início, com os dados que ele trouxe. */
  public static StartPoint by(String start, Map<String, Object> values) {
    return new StartPoint.Triggered(start, "def-" + start, values);
  }

  /** Cada Início leva à própria tarefa, {@code t-<id>}, e ao mesmo Fim. */
  public static Graph alternatives(Node... starts) {
    List<Node> nodes = new ArrayList<>(List.of(starts));
    List<Edge> edges = new ArrayList<>();
    for (Node start : starts) {
      String task = "t-" + start.id();
      nodes.add(RunGraphs.task(task));
      edges.add(link(start.id(), task));
      edges.add(link(task, "e"));
    }
    nodes.add(end("e"));
    return graph(nodes, edges).withDeclarations(declarations());
  }

  /** Os Inícios levam, por uma convergência, à mesma tarefa {@code t}. */
  public static Graph converging(Node... starts) {
    List<Node> nodes = new ArrayList<>(List.of(starts));
    List<Edge> edges = new ArrayList<>();
    for (Node start : starts) {
      edges.add(link(start.id(), "m"));
    }
    nodes.addAll(
        List.of(node("m", NodeKind.MERGE), RunGraphs.task("t"), end("e")));
    edges.addAll(List.of(link("m", "t"), link("t", "e")));
    return graph(nodes, edges).withDeclarations(declarations());
  }

  /** O Início com uma saída por tarefa, cada uma até o próprio Fim. */
  public static Graph fanning(Node start, String... tasks) {
    List<Node> nodes = new ArrayList<>(List.of(start));
    List<Edge> edges = new ArrayList<>();
    for (String task : tasks) {
      nodes.add(RunGraphs.task(task));
      nodes.add(end("e-" + task));
      edges.add(link(start.id(), task));
      edges.add(link(task, "e-" + task));
    }
    return graph(nodes, edges).withDeclarations(declarations());
  }

  /** As mensagens e os sinais dos outros desenhos de teste, juntos. */
  public static Declarations declarations() {
    Declarations messages = MessageGraphs.declarations();
    Declarations signals = SignalGraphs.declarations();
    List<ItemDeclaration> items = new ArrayList<>(messages.itemDefinitions());
    items.addAll(signals.itemDefinitions());
    return new Declarations(items, List.of(), List.of(), List.of(),
        signals.signals(), messages.messages());
  }
}
