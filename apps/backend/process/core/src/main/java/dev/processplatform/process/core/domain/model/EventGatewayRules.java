package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageTasks;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;

/**
 * O que a decisão por evento exige (BPMN 10.5.6): duas ou mais saídas, só para
 * blocos que esperam um evento, e um evento diferente em cada uma.
 *
 * <p>
 * NOTE: o destino com outra entrada, que a norma também proíbe, já é recusado
 * como ligação inválida ({@link ConnectionProblem}), porque os três blocos
 * aceitam uma entrada só.
 */
final class EventGatewayRules {

  private static final int FEWEST_TARGETS = 2;
  private static final Set<NodeKind> TARGETS = Set.of(NodeKind.WAIT_EVENT,
      NodeKind.TIMER, NodeKind.RECEIVE_TASK);

  private EventGatewayRules() {
  }

  /** Um evento esperado; {@code name} vazio é qualquer um do tipo. */
  private record Awaited(String type, String name) {

    boolean meets(Awaited other) {
      return type.equals(other.type())
          && (name == null || other.name() == null
              || name.equals(other.name()));
    }
  }

  /** Nenhum problema nos outros tipos de nó. */
  static List<ValidationIssue> of(Graph level, Node node) {
    if (node.kind() != NodeKind.EVENT_GATEWAY) {
      return List.of();
    }
    List<Node> targets = targetsOf(level, node);
    List<ValidationIssue> issues = new ArrayList<>(
        gatewayIssues(level, node, targets));
    for (Node target : targets) {
      issues.addAll(targetIssues(level, target));
    }
    issues.addAll(repeatedIssues(level.declarations(), targets));
    return issues;
  }

  private static List<Node> targetsOf(Graph level, Node gateway) {
    return level.edgesOutOf(gateway.id()).stream().map(Edge::target).distinct()
        .map(level::node).flatMap(Optional::stream).toList();
  }

  /** WHY: a decisão sem saída nenhuma já é acusada como bloco sem saída. */
  private static List<ValidationIssue> gatewayIssues(Graph level,
      Node gateway, List<Node> targets) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (!targets.isEmpty() && targets.size() < FEWEST_TARGETS) {
      issues.add(issue("event-gateway-outputs", gateway,
          "a decisão por evento precisa de duas ou mais saídas"));
    }
    boolean byTask = targets.stream()
        .anyMatch(target -> target.kind() == NodeKind.RECEIVE_TASK);
    boolean byEvent = targets.stream()
        .anyMatch(target -> waitsForMessage(level.declarations(), target));
    if (byTask && byEvent) {
      issues.add(issue("event-gateway-mixed-messages", gateway,
          "use Aguardar evento ou Receber mensagem para as mensagens desta "
              + "decisão, e não os dois"));
    }
    return issues;
  }

  private static boolean waitsForMessage(Declarations declarations,
      Node target) {
    return target.kind() == NodeKind.WAIT_EVENT
        && EventDefinitions.of(target, declarations).stream()
            .anyMatch(EventDefinition.MessageDefinition.class::isInstance);
  }

  private static List<ValidationIssue> targetIssues(Graph level,
      Node target) {
    if (!TARGETS.contains(target.kind())) {
      return List.of(issue("event-gateway-target", target,
          "depois da decisão por evento só entram Aguardar evento, "
              + "Temporizador e Receber mensagem"));
    }
    List<ValidationIssue> issues = new ArrayList<>();
    if (hasBoundary(level, target)) {
      issues.add(issue("event-gateway-target-boundary", target,
          "a etapa que recebe a mensagem de uma decisão por evento não aceita "
              + "evento de borda"));
    }
    if (target.data().has(NodeField.DEADLINE)) {
      issues.add(issue("event-gateway-target-deadline", target,
          "o prazo desta decisão é um Temporizador ligado a ela; apague o "
              + "prazo da espera")
          .about(NodeField.DEADLINE));
    }
    return issues;
  }

  private static boolean hasBoundary(Graph level, Node target) {
    return target.kind() == NodeKind.RECEIVE_TASK && level.nodes().stream()
        .anyMatch(node -> node.kind() == NodeKind.EXCEPTION
            && target.id().equals(node.parentId()));
  }

  /** WHY: dois destinos à espera do mesmo evento: o segundo nunca vence. */
  private static List<ValidationIssue> repeatedIssues(
      Declarations declarations, List<Node> targets) {
    List<ValidationIssue> issues = new ArrayList<>();
    List<Awaited> earlier = new ArrayList<>();
    for (Node target : targets) {
      List<Awaited> awaited = awaitedBy(declarations, target);
      if (awaited.stream()
          .anyMatch(event -> earlier.stream().anyMatch(event::meets))) {
        issues.add(issue("event-gateway-repeated-event", target,
            "dois caminhos esperam o mesmo evento; só o primeiro seria "
                + "escolhido"));
      }
      earlier.addAll(awaited);
    }
    return issues;
  }

  private static List<Awaited> awaitedBy(Declarations declarations,
      Node target) {
    List<Awaited> awaited = new ArrayList<>();
    MessageTasks.messageOf(target, declarations)
        .ifPresent(message -> awaited.add(messageNamed(message)));
    for (EventDefinition definition : EventDefinitions.of(target,
        declarations)) {
      awaitedBy(declarations, definition).ifPresent(awaited::add);
    }
    String eventName = target.data().text(NodeField.EVENT_NAME);
    if (target.kind() == NodeKind.WAIT_EVENT && awaited.isEmpty()
        && !Names.isBlank(eventName)) {
      awaited.add(new Awaited("event", Names.trim(eventName)));
    }
    return awaited;
  }

  /**
   * NOTE: a mensagem sem referência já é acusada no próprio bloco, e o sinal sem
   * referência é "qualquer sinal". Dois tempos podem conviver.
   */
  private static Optional<Awaited> awaitedBy(Declarations declarations,
      EventDefinition definition) {
    return switch (definition) {
      case EventDefinition.MessageDefinition message ->
        declarations.messageOf(message).map(EventGatewayRules::messageNamed);
      case EventDefinition.SignalDefinition signal when signal
          .signalRef() == null ->
        Optional.of(signalNamed(null));
      case EventDefinition.SignalDefinition signal ->
        declarations.signalOf(signal).map(SignalDeclaration::name)
            .map(EventGatewayRules::signalNamed);
      default -> Optional.empty();
    };
  }

  private static Awaited signalNamed(String name) {
    return new Awaited("signal", name);
  }

  private static Awaited messageNamed(MessageDeclaration message) {
    return new Awaited("message", message.name());
  }

  private static ValidationIssue issue(String code, Node node, String text) {
    return ValidationIssue.ofNode(code, node.id(),
        node.name() + ": " + text + ".");
  }
}
