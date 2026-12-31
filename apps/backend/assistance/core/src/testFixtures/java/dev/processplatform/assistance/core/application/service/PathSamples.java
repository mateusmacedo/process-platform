package dev.processplatform.assistance.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.domain.model.PathExplanationFact;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import dev.processplatform.assistance.core.domain.model.PathExplanationTask;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Um pedido de R$ 1.000,00 num processo que manda para a diretoria o que está
 * acima de 1.000. Os ids dos nós diferem das chaves de dado de propósito.
 */
public final class PathSamples {

  public static final String CARD = "c-1";
  public static final String BOARD = "b-1";
  public static final String RUN = "r-1";
  public static final String PROCESS = "p-1";
  public static final int VERSION = 3;
  public static final String REQUEST = "n-pedido";
  public static final String DECISION = "n-valor";
  public static final String SUBPROCESS = "n-sub";
  public static final String TASK = "t-1";
  public static final String EVENT = "e-1";
  public static final String CONDITION = "etapas.pedido.valor > 1000";
  public static final Instant DECIDED_AT = Instant
      .parse("2026-12-29T11:00:00Z");

  private PathSamples() {
  }

  public static AssistancePermission[] everyPathPermission() {
    return new AssistancePermission[]{AssistancePermission.READ_BOARDS,
        AssistancePermission.READ_EXECUTIONS,
        AssistancePermission.READ_PROCESSES, AssistancePermission.READ_TASKS};
  }

  public static Graph graph() {
    return Graph.of(nodes(), links());
  }

  /** O mesmo desenho dentro de um subprocesso embutido. */
  public static Graph embedded() {
    return Graph.of(List.of(Node.of(SUBPROCESS, NodeKind.SUBPROCESS, "Compra")
        .with(NodeField.PROCESS, graph())), List.of());
  }

  private static List<Node> nodes() {
    List<Node> nodes = new ArrayList<>();
    nodes.add(Node.of("n-inicio", NodeKind.START, "Início"));
    nodes.add(Node.of(REQUEST, NodeKind.HUMAN_TASK, "Pedido")
        .with(NodeField.KEY, "pedido")
        .with(NodeField.FIELDS, List.of(new StepField("campo-valor", "Valor",
            "number", true, null, "valor", null, null, null, null, null))));
    nodes.add(Node.of(DECISION, NodeKind.DECISION, "Valor do pedido")
        .with(NodeField.AUTOMATIC, true)
        .with(NodeField.BRANCHES, List.of(
            new Branch("alto", "Valor alto", CONDITION, null),
            new Branch("demais", "Demais", null, null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "demais"));
    nodes.add(Node.of("n-fim", NodeKind.END, "Fim"));
    return nodes;
  }

  private static List<Edge> links() {
    return List.of(Edge.of("a", "n-inicio", "out", REQUEST),
        Edge.of("b", REQUEST, "out", DECISION),
        Edge.of("c", DECISION, "alto", "n-fim"),
        Edge.of("d", DECISION, "demais", "n-fim"));
  }

  /** A mesma decisão, escolhida por uma pessoa. */
  public static Graph manual() {
    List<Node> nodes = new ArrayList<>(nodes());
    nodes.replaceAll(node -> node.id().equals(DECISION)
        ? node.with(NodeField.AUTOMATIC, false)
        : node);
    return Graph.of(nodes, links());
  }

  /** Como o editor grava: a etapa e o campo sem chave, lidos pelo título. */
  public static Graph withoutWrittenKeys() {
    List<Node> nodes = new ArrayList<>(nodes());
    nodes.replaceAll(node -> node.id().equals(REQUEST)
        ? Node.of(REQUEST, NodeKind.HUMAN_TASK, "Pedido")
            .with(NodeField.FIELDS, List.of(new StepField("campo-valor",
                "Valor", "number", true, null, null, null, null, null, null,
                null)))
        : node);
    return Graph.of(nodes, links());
  }

  /** A decisão com uma condição de onde não se tira o que ela lê. */
  public static Graph withAdvancedCondition() {
    List<Node> nodes = new ArrayList<>(nodes());
    nodes.replaceAll(node -> node.id().equals(DECISION)
        ? node.with(NodeField.BRANCHES, List.of(
            new Branch("alto", "Valor alto", "expressao_avancada", null),
            new Branch("demais", "Demais", null, null)))
        : node);
    return Graph.of(nodes, links());
  }

  public static PathExplanationCard card() {
    return new PathExplanationCard(CARD, BOARD, "col-1", Optional.of("k-1"));
  }

  public static PathExplanationRun run() {
    return run("", CARD, List.of());
  }

  /** A execução com as etapas sob o prefixo de endereço dado. */
  public static PathExplanationRun run(String prefix, String cardId,
      List<PathExplanationRun.Activation> activations) {
    return new PathExplanationRun(RUN, cardId, PROCESS, VERSION,
        data(prefix), List.of(prefix + DECISION + ":demais"), activations,
        Optional.of(new PathExplanationRun.Start("n-inicio", "Início")),
        Optional.empty(), Optional.empty(), Optional.empty());
  }

  public static Map<String, PathExplanationRun.StepData> data(String prefix) {
    return Map.of(prefix + REQUEST,
        new PathExplanationRun.StepData(Map.of("valor", 1000.0),
            Optional.empty(), Optional.empty(), Map.of(), List.of()),
        prefix + DECISION,
        new PathExplanationRun.StepData(Map.of(), Optional.of("Demais"),
            Optional.empty(), Map.of(), List.of()));
  }

  public static PathExplanationFact decided(String eventId, String step,
      String exit) {
    return new PathExplanationFact(eventId, "run.step-decided.v1", "system",
        DECIDED_AT, Optional.empty(), Optional.of(step),
        Optional.of("Valor do pedido"), List.of(exit), Optional.empty());
  }

  /** Uma pessoa concluiu a tarefa da etapa do pedido. */
  public static PathExplanationFact completed(String eventId,
      String activationId) {
    return new PathExplanationFact(eventId, "run.step-decided.v1", "p-ana",
        DECIDED_AT, Optional.of(activationId), Optional.of(REQUEST),
        Optional.of("Pedido"), List.of(), Optional.empty());
  }

  public static PathExplanationRun.Activation waitingForPerson(String id,
      String taskId) {
    return new PathExplanationRun.Activation(id, Optional.of(taskId), REQUEST,
        "Pedido", "person", Optional.empty(), Optional.empty());
  }

  public static PathExplanationTask task(String taskId, String cardId) {
    return new PathExplanationTask(taskId, cardId, RUN, REQUEST, "Pedido",
        "open", true, List.of(new PathExplanationTask.Candidate("role",
            Optional.of("role-buyers"))),
        Optional.empty());
  }
}
