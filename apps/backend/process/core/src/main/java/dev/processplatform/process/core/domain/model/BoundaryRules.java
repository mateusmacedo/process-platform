package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * O que a borda de uma atividade exige além da posição e da captura de erro
 * ({@link EventRules}): uma definição de evento, um só tempo, uma só borda por
 * declaração quando uma delas interrompe e o caminho próprio da que não
 * interrompe.
 */
final class BoundaryRules {

  /** A captura sem código: casa com qualquer um do mesmo tipo. */
  private static final String ANY = "*";

  private BoundaryRules() {
  }

  /** O que uma definição captura: o tipo e o código ou o nome. */
  private record Captured(EventDefinition.Type type, String code) {
  }

  static List<ValidationIssue> of(Graph level, Node boundary,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>(
        undefinedIssues(boundary, definitions));
    issues.addAll(TimerRules.of(boundary, definitions));
    issues.addAll(repeatedIssues(level, boundary, definitions));
    issues.addAll(BoundaryPathRule.of(level, boundary));
    return issues;
  }

  /**
   * A borda do formato antigo diz o gatilho num campo próprio, e segue valendo.
   */
  private static List<ValidationIssue> undefinedIssues(Node boundary,
      List<EventDefinition> definitions) {
    boolean referred = !boundary.data().eventDefinitionRefs().isEmpty();
    boolean legacy = !Names
        .isBlank(boundary.data().text(NodeField.EXCEPTION_TRIGGER));
    if (!definitions.isEmpty() || referred || legacy) {
      return List.of();
    }
    return List.of(EventRules.nodeIssue("boundary-without-definition",
        boundary, "escolha o evento que a borda da atividade captura",
        NodeField.EVENT_DEFINITIONS));
  }

  /**
   * WHY: quando uma interrompe, a outra que captura a mesma declaração depende
   * da ordem do desenho para disparar (BPMN 10.4.6). Cada tempo é declarado no
   * próprio evento e nunca se repete.
   */
  private static List<ValidationIssue> repeatedIssues(Graph level,
      Node boundary, List<EventDefinition> definitions) {
    Declarations declarations = level.declarations();
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : definitions) {
      Optional<Captured> captured = capturedBy(definition, declarations);
      Optional<Node> first = captured.isEmpty()
          ? Optional.empty()
          : earlierWith(level, boundary, captured.get());
      if (first.isPresent()) {
        issues.add(EventRules.issue("repeated-boundary-declaration", boundary,
            definition.id(),
            "o evento de borda \"" + first.get().name()
                + "\" já captura a mesma declaração de "
                + EventRules.nounOf(definition)
                + " nesta atividade, e um dos dois a interrompe; deixe só um",
            NodeField.EVENT_DEFINITIONS));
      }
    }
    return issues;
  }

  /** A borda anterior da atividade com a mesma captura, se uma interrompe. */
  private static Optional<Node> earlierWith(Graph level, Node boundary,
      Captured captured) {
    for (Node sibling : level.nodes()) {
      if (sibling.id().equals(boundary.id())) {
        return Optional.empty();
      }
      boolean conflicting = isSibling(sibling, boundary)
          && (interrupts(sibling) || interrupts(boundary));
      if (conflicting
          && capturesOf(sibling, level.declarations()).contains(captured)) {
        return Optional.of(sibling);
      }
    }
    return Optional.empty();
  }

  private static boolean isSibling(Node other, Node boundary) {
    return other.kind() == NodeKind.EXCEPTION && other.parentId() != null
        && other.parentId().equals(boundary.parentId());
  }

  /** Sem o campo, a borda interrompe, como o {@code cancelActivity} do BPMN. */
  static boolean interrupts(Node boundary) {
    return !Boolean.FALSE.equals(boundary.data().flag(NodeField.INTERRUPTING));
  }

  private static Set<Captured> capturesOf(Node boundary,
      Declarations declarations) {
    Set<Captured> captures = new LinkedHashSet<>();
    for (EventDefinition definition : EventDefinitions.of(boundary,
        declarations)) {
      capturedBy(definition, declarations).ifPresent(captures::add);
    }
    return captures;
  }

  private static Optional<Captured> capturedBy(EventDefinition definition,
      Declarations declarations) {
    return Optional.ofNullable(codeOf(definition, declarations))
        .map(code -> new Captured(definition.type(), code));
  }

  /**
   * O código ou o nome que a definição captura na execução: sem referência, ou
   * com o código em branco, qualquer um do tipo; {@code null} quando ela não
   * captura nada, como a que refere algo não declarado.
   */
  private static String codeOf(EventDefinition definition,
      Declarations declarations) {
    return switch (definition) {
      case EventDefinition.ErrorDefinition error -> error.errorRef() == null
          ? ANY
          : declarations.errorOf(error)
              .map(found -> codeOrAny(found.errorCode())).orElse(null);
      case EventDefinition.EscalationDefinition escalation -> escalation
          .escalationRef() == null
              ? ANY
              : declarations.escalationOf(escalation)
                  .map(found -> codeOrAny(found.escalationCode()))
                  .orElse(null);
      case EventDefinition.SignalDefinition signal -> signal
          .signalRef() == null
              ? ANY
              : declarations.signalOf(signal)
                  .map(found -> nameOrNone(found.name())).orElse(null);
      case EventDefinition.MessageDefinition message -> declarations
          .messageOf(message).map(found -> nameOrNone(found.name()))
          .orElse(null);
      case EventDefinition.TimerDefinition timer -> null;
      case EventDefinition.TerminateDefinition terminate -> null;
    };
  }

  private static String codeOrAny(String code) {
    return Names.isBlank(code) ? ANY : Names.trim(code);
  }

  private static String nameOrNone(String name) {
    return Names.isBlank(name) ? null : Names.trim(name);
  }
}
