package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.DataObjects;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Tudo o que impede o processo de fazer sentido ou de ser operado, com as
 * regras do editor do painel ({@code validation*.ts}, {@code document.ts} e
 * {@code subprocess-call.ts}) e o salto entre ramos de um bloco paralelo.
 * Puro: as expressões passam pela porta {@link ExpressionEngine}, as
 * atividades pela porta {@link ActivityTypes}, e as versões chamadas por
 * subprocesso e as conexões citadas pelos blocos chegam já lidas em
 * {@link PublishedGraphs} e {@link WorkspaceConnections}; os parceiros e as
 * versões que a colaboração cita, em {@link CollaborationReferences}.
 *
 * <p>
 * NOTE: a ordem é a do editor: raias; Início; por nó, na ordem do desenho,
 * entrada, saídas, ramos, exceção presa, campos e o que falta para operar;
 * blocos de atividade (ADR 0044); alcance e ciclo; subprocessos; pares; salto
 * entre ramos; ligações; dados; chamadas a subprocesso. O canvas interno de
 * cada subprocesso é validado à parte e resumido num problema do próprio nó
 * ({@code inner-issues}); os problemas de dentro saem de
 * {@link #validateLevel}.
 */
public final class GraphValidator {

  private final DataRules dataRules;
  private final CorrelationRules correlationRules;
  private final ActivityTypes activities;

  /** Sem catálogo de atividades: toda atividade escrita fica desconhecida. */
  public GraphValidator(ExpressionEngine expressions) {
    this(expressions, ActivityTypes.none());
  }

  public GraphValidator(ExpressionEngine expressions,
      ActivityTypes activities) {
    this.activities = Objects.requireNonNull(activities, "activities");
    this.dataRules = new DataRules(
        Objects.requireNonNull(expressions, "expressions"), activities);
    this.correlationRules = new CorrelationRules(expressions, activities);
  }

  /** O processo principal, sem versões chamadas nem conexões. */
  public List<ValidationIssue> validate(Graph graph) {
    return validate(graph, PublishedGraphs.none());
  }

  /** O processo principal, sem conexões no workspace. */
  public List<ValidationIssue> validate(Graph graph,
      PublishedGraphs published) {
    return validate(graph, published, WorkspaceConnections.none());
  }

  /** O processo principal, sem parceiros nem versões da colaboração lidos. */
  public List<ValidationIssue> validate(Graph graph,
      PublishedGraphs published, WorkspaceConnections connections) {
    return validate(graph, published, connections,
        CollaborationReferences.none());
  }

  /** O processo principal: as raias, as definições e o nível raiz. */
  public List<ValidationIssue> validate(Graph graph,
      PublishedGraphs published, WorkspaceConnections connections,
      CollaborationReferences references) {
    List<ValidationIssue> issues = new ArrayList<>(
        LaneRules.of(graph.lanes()));
    issues.addAll(DeclarationRules.of(graph));
    issues.addAll(correlationRules.of(graph));
    issues.addAll(CollaborationRules.of(graph, references));
    issues.addAll(MessageFlowRules.of(graph, references));
    issues.addAll(validateLevel(graph, null, published, connections));
    issues.addAll(CallRules.depthIssues(graph));
    return issues;
  }

  /** Um nível do desenho, sem conexões no workspace. */
  public List<ValidationIssue> validateLevel(Graph level, Node owner,
      PublishedGraphs published) {
    return validateLevel(level, owner, published, WorkspaceConnections.none());
  }

  /**
   * Um nível do desenho: o principal ({@code owner} {@code null}) ou o canvas
   * interno de um subprocesso, que lê as entradas declaradas pelo dono e vem
   * com as definições do processo. As regras do fluxo recebem o nível sem os
   * objetos de dados; as ligações e os itens deles são conferidos à parte.
   */
  public List<ValidationIssue> validateLevel(Graph drawn, Node owner,
      PublishedGraphs published, WorkspaceConnections connections) {
    Graph level = DataObjects.flowOf(drawn);
    List<Node> flowNodes = flowNodesOf(level);
    List<Node> starts = startsOf(flowNodes);
    List<ValidationIssue> issues = new ArrayList<>(startIssues(starts));
    issues.addAll(endIssues(flowNodes, starts));
    for (Node node : flowNodes) {
      issues.addAll(NodeRules.of(level, node));
      issues.addAll(EventRules.of(level, node));
      issues.addAll(MessageRules.ofTask(level, node));
      issues.addAll(OperationRules.of(level, node, activities));
    }
    issues.addAll(ActivityIssues.of(level, activities, connections));
    issues.addAll(FieldCheckRules.connectionsOf(level, connections));
    issues.addAll(flowIssues(level, flowNodes, starts));
    issues.addAll(innerIssues(level, flowNodes, published, connections));
    issues.addAll(PairRules.of(level));
    issues.addAll(ParallelJumpRule.of(level));
    issues.addAll(UndeclaredLoopRule.of(level));
    issues.addAll(edgeIssues(drawn));
    issues.addAll(DataObjectRules.of(drawn));
    issues.addAll(dataRules.of(level, owner));
    issues.addAll(CallRules.of(level, published));
    return issues;
  }

  /** Anotações ficam fora do fluxo. */
  private static List<Node> flowNodesOf(Graph level) {
    List<Node> nodes = new ArrayList<>();
    for (Node node : level.nodes()) {
      if (node.kind() != NodeKind.ANNOTATION) {
        nodes.add(node);
      }
    }
    return nodes;
  }

  private static List<Node> startsOf(List<Node> flowNodes) {
    List<Node> starts = new ArrayList<>();
    for (Node node : flowNodes) {
      if (node.kind() == NodeKind.START) {
        starts.add(node);
      }
    }
    return starts;
  }

  private static List<ValidationIssue> startIssues(List<Node> starts) {
    if (starts.isEmpty()) {
      return List.of(ValidationIssue.ofProcess("missing-start",
          "O processo não tem um bloco Início."));
    }
    if (starts.size() == 1) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node start : starts) {
      issues.add(ValidationIssue.ofNode("multiple-starts", start.id(),
          start.name() + ": o processo deve ter um só Início."));
    }
    return issues;
  }

  /** O nível que tem Início precisa ter ao menos um Fim (BPMN 10.4.3). */
  private static List<ValidationIssue> endIssues(List<Node> flowNodes,
      List<Node> starts) {
    boolean ended = flowNodes.stream()
        .anyMatch(node -> node.kind() == NodeKind.END);
    if (starts.isEmpty() || ended) {
      return List.of();
    }
    return List.of(ValidationIssue.ofProcess("missing-end",
        "O processo não tem um bloco Fim."));
  }

  /**
   * Nós fora do alcance do Início e nós presos num ciclo que nunca chega a um
   * Fim. Sem Início, "inalcançável" valeria para cada nó e só repetiria o
   * problema principal.
   */
  private static List<ValidationIssue> flowIssues(Graph level,
      List<Node> flowNodes, List<Node> starts) {
    if (starts.isEmpty()) {
      return List.of();
    }
    Map<String, List<String>> next = GraphPaths.next(level);
    Set<String> reachable = GraphPaths.walk(idsOf(starts), next);
    Set<String> reachingEnd = GraphPaths.reachingEnd(level);
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : flowNodes) {
      boolean linked = !level.edgesInto(node.id()).isEmpty()
          || node.parentId() != null;
      if (!reachable.contains(node.id()) && linked) {
        issues.add(ValidationIssue.ofNode("unreachable", node.id(),
            node.name() + " não é alcançado a partir do Início."));
      } else if (reachable.contains(node.id())
          && !reachingEnd.contains(node.id())
          && GraphPaths.isOnCycle(node.id(), next)) {
        issues.add(ValidationIssue.ofNode("no-exit", node.id(),
            node.name() + " está num ciclo sem saída para um Fim."));
      }
    }
    return issues;
  }

  private List<ValidationIssue> innerIssues(Graph level, List<Node> flowNodes,
      PublishedGraphs published, WorkspaceConnections connections) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : flowNodes) {
      Graph inner = node.data().process();
      if (node.kind() != NodeKind.SUBPROCESS || inner == null) {
        continue;
      }
      List<ValidationIssue> found = validateLevel(
          inner.withDeclarations(level.declarations()), node, published,
          connections);
      if (!found.isEmpty()) {
        issues.add(innerSummary(node, found));
      }
    }
    return issues;
  }

  private static ValidationIssue innerSummary(Node node,
      List<ValidationIssue> found) {
    boolean hasError = false;
    for (ValidationIssue issue : found) {
      hasError = hasError || issue.isError();
    }
    String noun = found.size() == 1 ? "problema" : "problemas";
    ValidationIssue summary = ValidationIssue.ofNode("inner-issues",
        node.id(), node.name() + ": o canvas interno tem " + found.size()
            + " " + noun + ".")
        .about(NodeField.PROCESS);
    return hasError ? summary : summary.warning();
  }

  private static List<ValidationIssue> edgeIssues(Graph level) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Edge edge : level.edges()) {
      ConnectionProblem.of(level, edge)
          .ifPresent(problem -> issues.add(ValidationIssue.ofEdge(
              "invalid-edge", edge.id(),
              "Conexão inválida: " + problem.text())));
    }
    return issues;
  }

  private static List<String> idsOf(List<Node> nodes) {
    List<String> ids = new ArrayList<>();
    for (Node node : nodes) {
      ids.add(node.id());
    }
    return ids;
  }
}
