package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * O que a captura no meio do fluxo exige: a espera por evento diz o que
 * aguarda, e o tempo dela ou do temporizador, quando vem numa definição de
 * evento, é o único do bloco.
 */
final class FlowCatchRules {

  private FlowCatchRules() {
  }

  /** Nenhum problema nos blocos que não capturam no meio do fluxo. */
  static List<ValidationIssue> of(Node node,
      List<EventDefinition> definitions) {
    return switch (node.kind()) {
      case TIMER -> timerIssues(node, definitions);
      case WAIT_EVENT -> waitIssues(node, definitions);
      default -> List.of();
    };
  }

  private static List<ValidationIssue> timerIssues(Node timer,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>(
        TimerRules.of(timer, definitions));
    boolean timedTwice = timer.data().has(NodeField.DURATION)
        || !Names.isBlank(timer.data().text(NodeField.UNTIL));
    if (timedTwice) {
      timeOf(definitions).ifPresent(time -> issues.add(
          EventRules.issue("conflicting-timer-field", timer, time.id(),
              "o tempo já está no evento; apague a duração e a data do bloco",
              NodeField.EVENT_DEFINITIONS)));
    }
    return issues;
  }

  /**
   * A espera do formato antigo diz o que aguarda pelo nome do evento, e segue
   * valendo.
   */
  private static List<ValidationIssue> waitIssues(Node wait,
      List<EventDefinition> definitions) {
    boolean described = NodeRules.hasEventDefinitions(wait)
        || !Names.isBlank(wait.data().text(NodeField.EVENT_NAME));
    if (!described) {
      return List.of(EventRules.nodeIssue("missing-event-definition", wait,
          "escolha o evento que o bloco espera", NodeField.EVENT_DEFINITIONS));
    }
    List<ValidationIssue> issues = new ArrayList<>(
        TimerRules.of(wait, definitions));
    timeOf(definitions).ifPresent(
        time -> issues.addAll(besideTheTime(wait, time, definitions)));
    return issues;
  }

  /**
   * WHY: o prazo da espera é uma extensão da plataforma, com uma saída própria,
   * e não o evento de tempo do BPMN. Com os dois, seriam dois tempos no mesmo
   * bloco, e só um deles tiraria a ficha dele.
   */
  private static List<ValidationIssue> besideTheTime(Node wait,
      EventDefinition.TimerDefinition time,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>();
    if (wait.data().has(NodeField.DEADLINE)) {
      issues.add(EventRules.nodeIssue("conflicting-deadline", wait,
          "a espera por um tempo não aceita prazo; apague o prazo da espera",
          NodeField.DEADLINE));
    }
    boolean onlyTimes = definitions.stream()
        .allMatch(EventDefinition.TimerDefinition.class::isInstance);
    if (!onlyTimes) {
      issues.add(EventRules.issue("timer-with-other-events", wait, time.id(),
          "a espera por um tempo não aceita outro evento no mesmo bloco",
          NodeField.EVENT_DEFINITIONS));
    }
    return issues;
  }

  private static Optional<EventDefinition.TimerDefinition> timeOf(
      List<EventDefinition> definitions) {
    return definitions.stream()
        .filter(EventDefinition.TimerDefinition.class::isInstance)
        .map(EventDefinition.TimerDefinition.class::cast).findFirst();
  }
}
