package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * A definição de tempo de uma borda, do temporizador ou da espera por evento:
 * um só entre a data, a duração e a repetição (BPMN, Table 10.101). O que cada
 * um diz é conferido com os dados do nível ({@link BoundaryTimeRules}).
 */
final class TimerRules {

  private TimerRules() {
  }

  static List<ValidationIssue> of(Node node,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>();
    boolean timed = false;
    for (EventDefinition definition : definitions) {
      if (definition instanceof EventDefinition.TimerDefinition timer) {
        if (timed) {
          issues.add(issue("repeated-timer-definition", node, timer,
              secondTimeText(node)));
        }
        issues.addAll(timeIssues(node, timer));
        timed = true;
      }
    }
    return issues;
  }

  private static String secondTimeText(Node node) {
    return isBoundary(node)
        ? "uma borda tem um só tempo; use outro evento de borda para o segundo"
        : "o bloco espera um só tempo; use outro bloco para o segundo";
  }

  /**
   * WHY: a repetição na borda que interrompe é um desenho válido, mas a
   * atividade sai no primeiro disparo, e quem a desenhou pode esperar os
   * outros. Por isso ela avisa, e não recusa (ADR 0060). No meio do fluxo, a
   * ficha sai na primeira ocorrência, e a repetição só diz quando ela é.
   */
  private static List<ValidationIssue> timeIssues(Node node,
      EventDefinition.TimerDefinition timer) {
    long times = Stream
        .of(timer.timeDate(), timer.timeDuration(), timer.timeCycle())
        .filter(time -> !Names.isBlank(time)).count();
    if (times == 0) {
      return List.of(issue("timer-without-time", node, timer,
          "indique a data, a duração ou a repetição do evento de tempo"));
    }
    if (times > 1) {
      return List.of(issue("timer-with-many-times", node, timer,
          "o evento de tempo aceita só um entre a data, a duração e a "
              + "repetição"));
    }
    if (!Names.isBlank(timer.timeCycle()) && isBoundary(node)
        && BoundaryRules.interrupts(node)) {
      return List.of(issue("timer-cycle-interrupting", node, timer,
          "a borda interrompe a atividade, e só a primeira ocorrência da "
              + "repetição vale; para repetir, use uma borda que não "
              + "interrompe")
          .warning());
    }
    return List.of();
  }

  private static boolean isBoundary(Node node) {
    return node.kind() == NodeKind.EXCEPTION;
  }

  private static ValidationIssue issue(String code, Node node,
      EventDefinition.TimerDefinition timer, String text) {
    return EventRules.issue(code, node, timer.id(), text,
        NodeField.EVENT_DEFINITIONS);
  }
}
