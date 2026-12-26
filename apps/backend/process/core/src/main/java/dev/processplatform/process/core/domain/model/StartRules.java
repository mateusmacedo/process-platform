package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * Os Inícios de um nível (BPMN 10.4.2 e 13.2.4). O processo principal tem um ou
 * mais, cada um sem gatilho ou à espera de um evento; o subprocesso desenhado
 * no próprio bloco tem um só, sem gatilho.
 */
final class StartRules {

  private static final String MULTIPLE = "multiple-starts";
  private static final Set<String> OLD_EVENT_TRIGGERS = Set.of("message",
      "schedule");

  private StartRules() {
  }

  /**
   * {@code owner} é o subprocesso dono do nível, ou {@code null} no principal.
   *
   * <p>
   * NOTE: na cópia de uma versão chamada, os Inícios por evento não valem
   * (BPMN 10.4.2), e o Início por onde a chamada começa é conferido no bloco
   * que chama ({@link CallRules}).
   */
  static List<ValidationIssue> of(Graph level, Node owner,
      List<Node> starts) {
    if (starts.isEmpty()) {
      return List.of(ValidationIssue.ofProcess("missing-start",
          "O processo não tem um bloco Início."));
    }
    if (owner == null) {
      return processIssues(level, starts);
    }
    return owner.data().called() == null
        ? subprocessIssues(starts)
        : List.of();
  }

  /**
   * O Início por evento na cópia de uma versão chamada. WHY: a chamada não
   * passa por ele, e a mensagem ou o sinal que ele refere está declarado no
   * processo chamado, e não no que chama.
   */
  static boolean isIgnoredByCall(Node owner, Node node) {
    return owner != null && owner.data().called() != null
        && node.kind() == NodeKind.START && node.data().hasEventDefinition();
  }

  /** WHY: a BPMN recomenda um só Início, e não proíbe os alternativos. */
  private static List<ValidationIssue> processIssues(Graph level,
      List<Node> starts) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (starts.size() > 1) {
      for (Node start : starts) {
        issues.add(ValidationIssue.ofNode(MULTIPLE, start.id(), start.name()
            + ": o processo tem mais de um Início, e cada execução começa por "
            + "um só.").warning());
      }
    }
    for (Node start : starts) {
      issues.addAll(eventIssues(level, start));
    }
    return issues;
  }

  private static List<ValidationIssue> subprocessIssues(List<Node> starts) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node start : starts) {
      if (starts.size() > 1) {
        issues.add(ValidationIssue.ofNode(MULTIPLE, start.id(),
            start.name() + ": o subprocesso deve ter um só Início."));
      }
      if (start.data().hasEventDefinition()) {
        issues.add(EventRules.nodeIssue("start-event-in-subprocess", start,
            "o Início de um subprocesso não espera um evento; ele começa quando "
                + "o fluxo chega ao bloco",
            NodeField.EVENT_DEFINITIONS));
      }
    }
    return issues;
  }

  private static List<ValidationIssue> eventIssues(Graph level, Node start) {
    List<EventDefinition> definitions = EventDefinitions.of(start,
        level.declarations());
    if (definitions.isEmpty()) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    if (OLD_EVENT_TRIGGERS.contains(oldTriggerOf(start))) {
      issues.add(EventRules.nodeIssue("conflicting-start-trigger", start,
          "o Início já espera um evento; apague o gatilho do formato antigo",
          NodeField.TRIGGER));
    }
    if (definitions.size() > 1) {
      issues.add(EventRules.nodeIssue("start-with-many-events", start,
          "o Início espera um só evento; use outro Início para o segundo",
          NodeField.EVENT_DEFINITIONS));
      return issues;
    }
    issues.addAll(signalIssues(start, definitions.getFirst()));
    issues.addAll(TimerRules.of(start, definitions));
    return issues;
  }

  private static String oldTriggerOf(Node start) {
    String trigger = start.data().text(NodeField.TRIGGER);
    return trigger == null ? "" : trigger;
  }

  /** WHY: sem o nome do sinal, não há o que assinar fora de uma execução. */
  private static List<ValidationIssue> signalIssues(Node start,
      EventDefinition definition) {
    boolean anySignal = definition instanceof EventDefinition.SignalDefinition signal
        && signal.signalRef() == null;
    if (!anySignal) {
      return List.of();
    }
    return List.of(EventRules.issue("missing-signal-reference", start,
        definition.id(), "escolha o sinal que inicia o processo",
        NodeField.EVENT_DEFINITIONS));
  }
}
