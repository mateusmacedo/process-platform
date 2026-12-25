package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Os desenhos com sinal dos testes do interpretador e da suíte. */
public final class SignalGraphs {

  public static final String STOP = "parada.geral";
  public static final String CLOSED = "lote.fechado";

  private SignalGraphs() {
  }

  /** O sinal com estrutura de dados ({@link #STOP}) e o sem ela. */
  public static Declarations declarations() {
    ItemDeclaration notice = new ItemDeclaration("aviso",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(ActivityField.of("motivo",
            "Motivo", ActivityField.Type.TEXT, true))),
        List.of(), Map.of());
    return new Declarations(List.of(notice), List.of(), List.of(), List.of(),
        List.of(signal("parada", STOP, "aviso"),
            signal("fechado", CLOSED, null)));
  }

  public static SignalDeclaration signal(String id, String name,
      String structureRef) {
    return new SignalDeclaration(id, name, structureRef, List.of(), Map.of());
  }

  /**
   * O nó que lança ou captura o sinal; sem {@code signalId}, a captura pega
   * qualquer um.
   */
  public static Node defining(Node node, String signalId) {
    return node.with(NodeField.EVENT_DEFINITIONS, List.of(
        EventDefinition.SignalDefinition.of("def-" + node.id(), signalId)));
  }

  /** O fim ou o evento intermediário que difunde o sinal. */
  public static Node throwing(String id, NodeKind kind, String signalId) {
    return defining(node(id, kind), signalId);
  }

  public static Node waiting(String id, String signalId) {
    return defining(node(id, NodeKind.WAIT_EVENT), signalId);
  }

  public static Node catching(String id, String parentId, String signalId) {
    return defining(RunGraphs.exception(id, parentId), signalId);
  }

  /** Guarda a carga capturada pelo nó na chave. */
  public static Node capturing(Node node, String key) {
    return node.with(NodeField.EVENT_OUTPUTS,
        List.of(new EventOutput("def-" + node.id(), key)));
  }

  /**
   * O Início, a espera e o Fim, com a saída "Evento recebido" até a tarefa
   * "next".
   */
  public static Graph awaiting(Node wait) {
    return graph(
        List.of(node("s", NodeKind.START), wait, RunGraphs.task("next"),
            end("e")),
        List.of(link("s", wait.id()),
            link(wait.id(), Ports.RECEIVED, "next"), link("next", "e")))
        .withDeclarations(declarations());
  }

  /**
   * A etapa guardada pelas bordas entre o Início e a tarefa "after"; cada
   * borda leva à tarefa "r-" mais o id dela.
   */
  public static Graph guarded(Node middle, Node... boundaries) {
    return ErrorGraphs.guarded(middle, boundaries)
        .withDeclarations(declarations());
  }

  /**
   * Os caminhos de uma abertura paralela, cada um até o próprio Fim ou até o
   * Fim que ele já traz.
   */
  @SafeVarargs
  public static Graph parallel(List<Node>... paths) {
    String[] branches = new String[paths.length];
    for (int index = 0; index < paths.length; index++) {
      branches[index] = "b" + index;
    }
    List<Node> nodes = new ArrayList<>(List.of(node("s", NodeKind.START),
        RunGraphs.split("p", branches)));
    List<Edge> edges = new ArrayList<>(List.of(link("s", "p")));
    for (int index = 0; index < paths.length; index++) {
      nodes.addAll(paths[index]);
      path(nodes, edges, branches[index], paths[index]);
    }
    return graph(nodes, edges).withDeclarations(declarations());
  }

  private static void path(List<Node> nodes, List<Edge> edges, String branch,
      List<Node> path) {
    edges.add(link("p", branch, path.getFirst().id()));
    for (int index = 0; index + 1 < path.size(); index++) {
      edges.add(leaving(path.get(index), path.get(index + 1).id()));
    }
    Node last = path.getLast();
    if (last.kind() != NodeKind.END) {
      nodes.add(end("e-" + branch));
      edges.add(leaving(last, "e-" + branch));
    }
  }

  /** A ligação que sai do nó, pela porta do recebido na espera por evento. */
  static Edge leaving(Node source, String target) {
    return source.kind() == NodeKind.WAIT_EVENT
        ? link(source.id(), Ports.RECEIVED, target)
        : link(source.id(), target);
  }

  /** O desenho mais a borda e a tarefa "r-" mais o id dela, até um Fim. */
  public static Graph withBoundary(Graph drawn, Node boundary) {
    String recovery = "r-" + boundary.id();
    List<Node> nodes = new ArrayList<>(drawn.nodes());
    nodes.add(boundary);
    nodes.add(RunGraphs.task(recovery));
    nodes.add(end("e-" + recovery));
    List<Edge> edges = new ArrayList<>(drawn.edges());
    edges.add(link(boundary.id(), recovery));
    edges.add(link(recovery, "e-" + recovery));
    return graph(nodes, edges).withDeclarations(declarations());
  }

  /** O subprocesso com o Início, o nó do meio e o Fim. */
  public static Node wrapping(String id, Node middle) {
    Graph inner = graph(
        List.of(node(id + "-s", NodeKind.START), middle, end(id + "-e")),
        List.of(link(id + "-s", middle.id()), leaving(middle, id + "-e")));
    return RunGraphs.subprocess(id, inner);
  }
}
