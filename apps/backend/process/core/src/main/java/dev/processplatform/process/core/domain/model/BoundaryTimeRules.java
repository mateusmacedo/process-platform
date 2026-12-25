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
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O que a data e a duração de uma borda dizem: o texto em ISO 8601 ou a
 * expressão que o calcula.
 *
 * <p>
 * WHY: o relógio arma quando a atividade começa, e por isso a expressão só lê o
 * que veio antes da atividade, e não o que ela mesma produz.
 */
final class BoundaryTimeRules {

  private static final Form DATE = new Form("a data", IsoTime::isMoment,
      "2026-12-25T10:00");
  private static final Form DURATION = new Form("a duração",
      IsoTime::isDuration, "PT30M ou P2D");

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
    if (node.kind() != NodeKind.EXCEPTION || node.parentId() == null) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    for (EventDefinition definition : EventDefinitions.of(node,
        level.declarations())) {
      if (definition instanceof EventDefinition.TimerDefinition timer) {
        DataContext before = new DataContext(steps, inputs,
            GraphPaths.upstream(level, node.parentId()));
        timeIssue(node, timer.id(), timer.timeDate(), DATE, before)
            .ifPresent(issues::add);
        timeIssue(node, timer.id(), timer.timeDuration(), DURATION, before)
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  private Optional<ValidationIssue> timeIssue(Node boundary,
      String definitionId, String written, Form form, DataContext before) {
    String time = written == null ? "" : Names.trim(written);
    if (time.isEmpty() || form.accepts().test(time)) {
      return Optional.empty();
    }
    if (isWrongConstant(time, form)) {
      return Optional.of(EventRules.issue("timer-not-iso", boundary,
          definitionId, form.noun() + " precisa estar em ISO 8601, como "
              + form.example(),
          NodeField.EVENT_DEFINITIONS));
    }
    return ExpressionFinding.of(expressions, time, before)
        .map(finding -> EventRules
            .issue("timer-expression", boundary, definitionId,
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
