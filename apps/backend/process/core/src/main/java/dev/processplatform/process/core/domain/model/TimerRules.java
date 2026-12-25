package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * A definição de tempo de uma borda: um só entre a data, a duração e a
 * repetição (BPMN, Table 10.101). O que a data e a duração dizem é conferido
 * com os dados do nível ({@link BoundaryTimeRules}).
 */
final class TimerRules {

  private TimerRules() {
  }

  static List<ValidationIssue> of(Node boundary,
      List<EventDefinition> definitions) {
    List<ValidationIssue> issues = new ArrayList<>();
    boolean timed = false;
    for (EventDefinition definition : definitions) {
      if (definition instanceof EventDefinition.TimerDefinition timer) {
        if (timed) {
          issues.add(issue("repeated-timer-definition", boundary, timer,
              "uma borda tem um só tempo; use outro evento de borda para o "
                  + "segundo"));
        }
        issues.addAll(timeIssues(boundary, timer));
        timed = true;
      }
    }
    return issues;
  }

  /**
   * WHY: a repetição é lida e gravada para o desenho não a perder, e recusada
   * aqui enquanto a execução não a dispara.
   */
  private static List<ValidationIssue> timeIssues(Node boundary,
      EventDefinition.TimerDefinition timer) {
    long times = Stream
        .of(timer.timeDate(), timer.timeDuration(), timer.timeCycle())
        .filter(time -> !Names.isBlank(time)).count();
    if (times == 0) {
      return List.of(issue("timer-without-time", boundary, timer,
          "indique a data ou a duração do evento de tempo"));
    }
    if (times > 1) {
      return List.of(issue("timer-with-many-times", boundary, timer,
          "o evento de tempo aceita só um entre a data, a duração e a "
              + "repetição"));
    }
    if (!Names.isBlank(timer.timeCycle())) {
      return List.of(issue("timer-cycle-unsupported", boundary, timer,
          "a repetição do evento de tempo ainda não é executada; use a data "
              + "ou a duração"));
    }
    return List.of();
  }

  private static ValidationIssue issue(String code, Node boundary,
      EventDefinition.TimerDefinition timer, String text) {
    return EventRules.issue(code, boundary, timer.id(), text,
        NodeField.EVENT_DEFINITIONS);
  }
}
