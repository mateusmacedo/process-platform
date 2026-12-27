package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.defining;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;

/**
 * Os eventos do próprio fluxo nos testes: o temporizador e a espera com o tempo
 * numa definição de evento, o marco e o fim de término.
 */
public final class FlowEventGraphs {

  /** A última semântica sem o tempo na definição e sem o término. */
  public static final Semantics WITHOUT_FLOW_EVENTS = new Semantics(5);

  /** O desfecho do fim de término dos testes. */
  public static final String CANCELLED = "Cancelado";

  private FlowEventGraphs() {
  }

  /** A definição tem o id {@code def-<id>}. */
  public static Node lasting(String id, NodeKind kind, String duration) {
    return defining(node(id, kind),
        EventDefinition.TimerDefinition.after("def-" + id, duration));
  }

  /** A definição tem o id {@code def-<id>}. */
  public static Node dated(String id, NodeKind kind, String date) {
    return defining(node(id, kind),
        EventDefinition.TimerDefinition.at("def-" + id, date));
  }

  /** A definição tem o id {@code def-<id>}. */
  public static Node cycling(String id, NodeKind kind, String cycle) {
    return defining(node(id, kind),
        EventDefinition.TimerDefinition.every("def-" + id, cycle));
  }

  /** O Início, os nós dados, um atrás do outro, e o Fim {@code e}. */
  public static Graph chain(Node... middle) {
    List<Node> nodes = new ArrayList<>();
    List<Edge> edges = new ArrayList<>();
    Node last = node("s", NodeKind.START);
    nodes.add(last);
    for (Node node : middle) {
      edges.add(SignalGraphs.leaving(last, node.id()));
      nodes.add(node);
      last = node;
    }
    edges.add(SignalGraphs.leaving(last, "e"));
    nodes.add(end("e"));
    return graph(nodes, edges);
  }

  /** O fim de término, com o desfecho {@link #CANCELLED}. */
  public static Node terminating(String id) {
    return defining(end(id).with(NodeField.OUTCOME, "cancelled"),
        EventDefinition.TerminateDefinition.of("def-" + id));
  }

  /** O evento de lançamento sem gatilho, que registra o marco. */
  public static Node milestone(String id, String name) {
    return node(id, NodeKind.THROW_EVENT).with(NodeField.MILESTONE, name);
  }

  /** O lançamento de uma mensagem, um sinal e duas escalações, nesta ordem. */
  public static Node throwingSeveral(String id) {
    return defining(node(id, NodeKind.THROW_EVENT),
        EventDefinition.MessageDefinition.of("def-m", "cancelado"),
        EventDefinition.SignalDefinition.of("def-s", "fechado"),
        EventDefinition.EscalationDefinition.of("def-late", "atraso"),
        EventDefinition.EscalationDefinition.of("def-limit", "limite"));
  }

  /**
   * Um processo com cada evento do fluxo. Ele para na espera da mensagem "wm",
   * depois no tempo "wt" e, com o sinal já lançado e recebido, nas tarefas
   * "conferir" e "aprovar", que leva ao fim de término.
   */
  public static Graph everyEvent() {
    Node escalated = EscalationGraphs.nonInterrupting(
        EscalationGraphs.catching("bl", "sp", "limite"));
    List<Node> nodes = List.of(node("s", NodeKind.START),
        milestone("m", "Separação"),
        MessageGraphs.throwing("sm", NodeKind.THROW_EVENT, "cancelado"),
        MessageGraphs.waiting("wm", "cancelado"),
        lasting("wt", NodeKind.TIMER, "PT1H"), failing(), end("e"), escalated,
        end("e-bl"), ErrorGraphs.catching("be", "sp", "credito"),
        RunGraphs.split("p", "a", "b"),
        SignalGraphs.waiting("ws", "fechado"), RunGraphs.task("conferir"),
        end("e-ws"),
        SignalGraphs.throwing("ts", NodeKind.THROW_EVENT, "fechado"),
        RunGraphs.task("aprovar"), terminating("x"));
    List<Edge> edges = List.of(link("s", "m"), link("m", "sm"),
        link("sm", "wm"), link("wm", Ports.RECEIVED, "wt"), link("wt", "sp"),
        link("sp", "e"), link("bl", "e-bl"), link("be", "p"),
        link("p", "a", "ws"), link("ws", Ports.RECEIVED, "conferir"),
        link("conferir", "e-ws"), link("p", "b", "ts"), link("ts", "aprovar"),
        link("aprovar", "x"));
    return graph(nodes, edges).withDeclarations(eachDeclaration());
  }

  private static Node failing() {
    Node error = ErrorGraphs.throwing("ie", "credito").with(NodeField.OUTCOME,
        "rejected");
    return RunGraphs.subprocess("sp",
        graph(
            List.of(node("is", NodeKind.START), EscalationGraphs.throwing("ix",
                NodeKind.THROW_EVENT, "limite"), error),
            List.of(link("is", "ix"), link("ix", "ie"))));
  }

  /** As mensagens, os sinais, os erros e as escalações dos testes. */
  public static Declarations eachDeclaration() {
    Declarations messages = MessageGraphs.declarations();
    Declarations escalations = EscalationGraphs.declarations();
    List<ItemDeclaration> items = new ArrayList<>(messages.itemDefinitions());
    items.addAll(escalations.itemDefinitions());
    return new Declarations(items, escalations.errors(), List.of(),
        escalations.escalations(), SignalGraphs.declarations().signals(),
        messages.messages());
  }
}
