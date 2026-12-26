package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StartSchedule;

/**
 * A definição de tempo de uma borda, do Início, do temporizador ou da espera:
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
        issues.addAll(zoneIssues(node, timer));
        timed = true;
      }
    }
    return issues;
  }

  /**
   * WHY: só o tempo do Início é lido num fuso. O fuso escrito em outro evento
   * não mudaria nada, e por isso é recusado, e não ignorado.
   */
  private static List<ValidationIssue> zoneIssues(Node node,
      EventDefinition.TimerDefinition timer) {
    if (Names.isBlank(timer.timeZone())) {
      return List.of();
    }
    if (node.kind() != NodeKind.START) {
      return List.of(issue("timer-zone-not-allowed", node, timer,
          "só o tempo do Início aceita fuso horário; escreva a data com o "
              + "deslocamento, como 2026-12-25T10:00-03:00"));
    }
    return StartSchedule.isTimeZone(Names.trim(timer.timeZone()))
        ? List.of()
        : List.of(issue("timer-unknown-zone", node, timer,
            "o fuso horário não existe; use um nome da base IANA, como "
                + "America/Sao_Paulo"));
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
    boolean start = node.kind() == NodeKind.START;
    if (times == 0) {
      return List.of(issue("timer-without-time", node, timer, start
          ? "indique a data ou a repetição do Início por tempo"
          : "indique a data, a duração ou a repetição do evento de tempo"));
    }
    if (times > 1) {
      return List.of(issue("timer-with-many-times", node, timer, start
          ? "o Início por tempo aceita só a data ou a repetição, uma das duas"
          : "o evento de tempo aceita só um entre a data, a duração e a "
              + "repetição"));
    }
    if (start && !Names.isBlank(timer.timeDuration())) {
      return List.of(durationAtStart(node, timer.id()));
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

  /**
   * WHY: a BPMN não diz de onde a duração contaria antes de o processo começar.
   * Contada da ativação, ela o começaria num instante que ninguém escreveu, de
   * novo a cada versão do vínculo.
   */
  static ValidationIssue durationAtStart(Node node, String definitionId) {
    return EventRules.issue("timer-duration-not-allowed", node, definitionId,
        "o tempo do Início não pode ser uma duração; escreva a data, como "
            + "2026-12-25T10:00, ou a repetição, como R/P1D",
        NodeField.EVENT_DEFINITIONS);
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
