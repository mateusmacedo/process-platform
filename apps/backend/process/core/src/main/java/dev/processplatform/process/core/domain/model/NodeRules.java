package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.FieldType;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InputLimit;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OutputPort;
import dev.processplatform.process.graph.domain.model.PortMeaning;
import dev.processplatform.process.graph.domain.model.Ports;

/**
 * Os problemas que dependem só do nó e das ligações dele, na ordem do editor
 * ({@code validation-nodes.ts}): entrada, saídas, quantidade e nome dos
 * ramos, exceção presa, campos com formato, campos a preencher e o que falta
 * para operar.
 */
final class NodeRules {

  /** O que cada tipo precisa ter preenchido para ser operado (aviso). */
  private static final Map<NodeKind, List<OperationalField>> OPERATIONAL = Map
      .of(NodeKind.HUMAN_TASK,
          List.of(new OperationalField(NodeField.ROLE,
              "não tem papel responsável")),
          NodeKind.APPROVAL,
          List.of(
              new OperationalField(NodeField.ROLE, "não tem papel aprovador")),
          NodeKind.AUTOMATED_TASK,
          List.of(new OperationalField(NodeField.SYSTEM,
              "não indica o sistema que executa a operação")),
          NodeKind.SEND_MESSAGE,
          List.of(
              new OperationalField(NodeField.RECIPIENT, "não tem destinatário"),
              new OperationalField(NodeField.CHANNEL, "não indica o canal")),
          NodeKind.WAIT_EVENT,
          List.of(new OperationalField(NodeField.EVENT_NAME,
              "não indica o evento aguardado")),
          NodeKind.END, List.of(new OperationalField(NodeField.OUTCOME,
              "não tem desfecho definido")));

  private record OperationalField(NodeField field, String text) {
  }

  private NodeRules() {
  }

  static List<ValidationIssue> of(Graph graph, Node node) {
    List<Edge> incoming = graph.edgesInto(node.id());
    List<Edge> outgoing = graph.edgesOutOf(node.id());
    List<ValidationIssue> issues = new ArrayList<>();
    issues.addAll(inputIssues(node, incoming));
    issues.addAll(outputIssues(node, outgoing));
    issues.addAll(branchCountIssues(node));
    issues.addAll(FieldRules.branchNameIssues(node));
    issues.addAll(exceptionIssues(graph, node));
    issues.addAll(FieldRules.formatIssues(node));
    issues.addAll(StepFieldRules.of(node));
    issues.addAll(operationalIssues(node));
    return issues;
  }

  private static List<ValidationIssue> inputIssues(Node node,
      List<Edge> incoming) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (node.type().input() != InputLimit.NONE && incoming.isEmpty()) {
      issues.add(ValidationIssue.ofNode("no-input", node.id(),
          node.name() + " não tem conexão de entrada."));
    }
    if (node.type().gathers() && incoming.size() == 1) {
      issues.add(ValidationIssue.ofNode("few-inputs", node.id(),
          node.name() + " precisa reunir pelo menos dois caminhos."));
    }
    return issues;
  }

  /**
   * Toda saída precisa levar a algum lugar: a única, cada ramo, cada desfecho.
   */
  private static List<ValidationIssue> outputIssues(Node node,
      List<Edge> outgoing) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (OutputPort port : Ports.outputsOf(node)) {
      if (!isLinked(port, outgoing)) {
        issues.add(unlinkedOutput(node, port));
      }
    }
    return issues;
  }

  private static boolean isLinked(OutputPort port, List<Edge> outgoing) {
    for (Edge edge : outgoing) {
      if (edge.outputPort().equals(port.id())) {
        return true;
      }
    }
    return false;
  }

  private static ValidationIssue unlinkedOutput(Node node, OutputPort port) {
    String name = node.name();
    if (port.meaning().isBranch()) {
      return ValidationIssue
          .ofNodeItem("branch-unlinked", node.id(), port.id(),
              name + ": o ramo \"" + port.label() + "\" não está conectado.")
          .about(NodeField.BRANCHES);
    }
    boolean labeled = port.label() != null && !port.label().isEmpty();
    if (labeled && port.meaning() != PortMeaning.EXCEPTION) {
      return ValidationIssue.ofItemOfNode("port-unlinked", port.id(),
          node.id(),
          name + ": a saída \"" + port.label() + "\" não está conectada.");
    }
    return ValidationIssue.ofNode("no-output", node.id(),
        name + " não tem conexão de saída.");
  }

  private static List<ValidationIssue> branchCountIssues(Node node) {
    boolean tooFew = node.type().hasBranches()
        && node.data().branches().size() < 2;
    if (!tooFew) {
      return List.of();
    }
    return List.of(ValidationIssue
        .ofNode("few-branches", node.id(),
            node.name() + " precisa de pelo menos dois ramos.")
        .about(NodeField.BRANCHES));
  }

  private static List<ValidationIssue> exceptionIssues(Graph graph,
      Node node) {
    if (node.kind() != NodeKind.EXCEPTION) {
      return List.of();
    }
    Optional<Node> parent = node.parentId() == null
        ? Optional.empty()
        : graph.node(node.parentId());
    if (parent.isPresent() && parent.get().type().acceptsExceptions()) {
      return List.of();
    }
    return List.of(ValidationIssue.ofNode("detached-exception", node.id(),
        node.name() + " precisa estar preso a uma atividade: tarefa, "
            + "aprovação, envio, recebimento, subprocesso ou para cada."));
  }

  /**
   * O bloco que executa a atividade do catálogo opera pela atividade e pela
   * conexão (ADR 0044), e o envio de uma mensagem declarada, pela mensagem: o
   * sistema, o destinatário e o canal ficam só como descrição, sem aviso.
   */
  private static List<ValidationIssue> operationalIssues(Node node) {
    if (ActivityIssues.worksByItself(node)) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    for (OperationalField entry : OPERATIONAL.getOrDefault(node.kind(),
        List.of())) {
      boolean described = entry.field() == NodeField.EVENT_NAME
          && hasEventDefinitions(node);
      if (!described && isMissing(node, entry.field())) {
        issues.add(ValidationIssue
            .ofNode("incomplete-" + entry.field().jsonName(), node.id(),
                node.name() + " " + entry.text() + ".")
            .warning().about(entry.field()));
      }
    }
    return issues;
  }

  /** As definições de evento já dizem o que a espera aguarda. */
  private static boolean hasEventDefinitions(Node node) {
    return !node.data().eventDefinitions().isEmpty()
        || !node.data().eventDefinitionRefs().isEmpty();
  }

  /** Texto em branco falta; o canal e o desfecho faltam só sem valor. */
  private static boolean isMissing(Node node, NodeField field) {
    if (field.type() == FieldType.CHOICE) {
      return !node.data().has(field);
    }
    return Names.isBlank(node.data().text(field));
  }
}
