package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventDefinitions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.IsoTime;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.TimerCycle;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O que a data, a duração e a repetição de uma borda, de um temporizador ou de
 * uma espera por evento dizem: o texto em ISO 8601 ou a expressão que o
 * calcula.
 *
 * <p>
 * WHY: o relógio arma quando a atividade ou a espera começa, e por isso a
 * expressão só lê o que veio antes dela, e não o que ela mesma produz.
 */
final class BoundaryTimeRules {

  private static final Form DATE = new Form("a data", IsoTime::isMoment,
      "2026-12-25T10:00");
  private static final Form DURATION = new Form("a duração",
      IsoTime::isDuration, "PT30M ou P2D");
  private static final Form CYCLE = new Form("a repetição", TimerCycle::isCycle,
      "R3/PT1H ou R/P1D");

  private final ExpressionEngine expressions;

  BoundaryTimeRules(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  /** O nome do tempo nos textos, a forma que ele aceita e um exemplo. */
  private record Form(String noun, Predicate<String> accepts, String example) {
  }

  /** {@code steps} e {@code inputs} são os dados oferecidos no nível. */
  List<ValidationIssue> of(Graph level, Node node, List<OfferedStep> steps,
      Set<String> inputs) {
    Optional<String> armedAt = armedAt(node);
    if (armedAt.isEmpty()) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        level.declarations())) {
      if (definition instanceof EventDefinition.TimerDefinition timer) {
        DataContext before = new DataContext(steps, inputs,
            GraphPaths.upstream(level, armedAt.get()));
        timeIssue(node, timer.id(), timer.timeDate(), DATE, before)
            .ifPresent(issues::add);
        timeIssue(node, timer.id(), timer.timeDuration(), DURATION, before)
            .ifPresent(issues::add);
        cycleLimit(node, timer)
            .or(() -> timeIssue(node, timer.id(), timer.timeCycle(), CYCLE,
                before))
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  /**
   * O nó em que o relógio arma: a atividade da borda, ou o próprio nó no meio
   * do fluxo. Vazio na borda solta e nos demais, que não esperam um tempo.
   */
  private static Optional<String> armedAt(Node node) {
    return switch (node.kind()) {
      case EXCEPTION -> Optional.ofNullable(node.parentId());
      case TIMER, WAIT_EVENT -> Optional.of(node.id());
      default -> Optional.empty();
    };
  }

  /**
   * O ciclo escrito em ISO 8601 que nunca acontece ou que acontece rápido
   * demais. O calculado por expressão é conferido quando o relógio arma.
   */
  private static Optional<ValidationIssue> cycleLimit(Node node,
      EventDefinition.TimerDefinition timer) {
    if (Names.isBlank(timer.timeCycle())) {
      return Optional.empty();
    }
    TimerCycle.Problem problem = TimerCycle
        .problemOf(Names.trim(timer.timeCycle()));
    if (problem == TimerCycle.Problem.NO_REPETITION) {
      return Optional.of(EventRules.issue("timer-cycle-without-repetition",
          node, timer.id(), "a repetição precisa acontecer ao menos uma "
              + "vez; o número depois do R é o total de ocorrências",
          NodeField.EVENT_DEFINITIONS));
    }
    if (problem == TimerCycle.Problem.TOO_SHORT) {
      return Optional.of(EventRules.issue("timer-cycle-too-short", node,
          timer.id(),
          "o intervalo da repetição precisa ser de pelo menos 1 minuto",
          NodeField.EVENT_DEFINITIONS));
    }
    return Optional.empty();
  }

  private Optional<ValidationIssue> timeIssue(Node node, String definitionId,
      String written, Form form, DataContext before) {
    String time = written == null ? "" : Names.trim(written);
    if (time.isEmpty() || form.accepts().test(time)) {
      return Optional.empty();
    }
    if (isWrongConstant(time, form)) {
      return Optional.of(EventRules.issue("timer-not-iso", node, definitionId,
          form.noun() + " precisa estar em ISO 8601, como " + form.example(),
          NodeField.EVENT_DEFINITIONS));
    }
    return ExpressionFinding.of(expressions, time, before)
        .map(finding -> EventRules
            .issue("timer-expression", node, definitionId,
                form.noun() + " não está em ISO 8601 e é lida como expressão: "
                    + finding.text(),
                NodeField.EVENT_DEFINITIONS)
            .withSeverity(finding.severity()));
  }

  /**
   * WHY: {@code 2026-12-25}, sem o horário, é uma conta válida na linguagem
   * das expressões. A que não lê dado nenhum dá sempre o mesmo resultado, e por
   * isso é calculada já na publicação.
   */
  private boolean isWrongConstant(String time, Form form) {
    return expressions
        .check(time) instanceof ExpressionEngine.Checked checked
        && checked.references().isEmpty() && !isTime(
            expressions.evaluate(time, ExpressionEngine.Scope.EMPTY), form);
  }

  private static boolean isTime(ExpressionEngine.Evaluation result,
      Form form) {
    return result instanceof ExpressionEngine.Evaluated(Object value)
        && value instanceof String text
        && form.accepts().test(Names.trim(text));
  }
}
