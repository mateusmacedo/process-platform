package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Broken;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Check;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * As expressões da etapa que se repete: a origem, que lê o mesmo que a etapa,
 * e a condição de conclusão, que lê também a repetição e as respostas já dadas
 * à própria etapa.
 *
 * <p>
 * NOTE: a expressão que não lê dado nenhum tem sempre o mesmo resultado, e por
 * isso ele se confere aqui. O da que lê dado só se conhece na execução.
 */
final class RepetitionDataRules {

  private final ExpressionEngine expressions;

  /** O que se confere, com o que ela lê e por que um resultado não serve. */
  private record Reading(String expression, DataContext context,
      Function<Object, Optional<String>> problemOf) {
  }

  RepetitionDataRules(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  /** No máximo um problema por expressão. */
  List<ValidationIssue> of(Node node, DataContext context) {
    if (!RepeatedSteps.isRepeated(node)) {
      return List.of();
    }
    Repetition written = node.data().repetition();
    List<ValidationIssue> issues = new ArrayList<>();
    sourceOf(written, context).flatMap(this::findingOf)
        .map(finding -> issueOf("repetition-source-expression", node,
            "a origem da repetição", finding))
        .ifPresent(issues::add);
    conditionOf(written, context.forCompletionOf(node))
        .flatMap(this::findingOf)
        .map(finding -> issueOf("repetition-condition-expression", node,
            "a condição de conclusão", finding))
        .ifPresent(issues::add);
    return issues;
  }

  private static Optional<Reading> sourceOf(Repetition written,
      DataContext context) {
    if (!written.hasSourceExpression()) {
      return Optional.empty();
    }
    return StepRepetition.Origin.fromValue(written.source().kind())
        .filter(StepRepetition.Origin::needsExpression)
        .map(origin -> new Reading(Names.trim(written.source().expression()),
            context, origin::problemOf));
  }

  private static Optional<Reading> conditionOf(Repetition written,
      DataContext context) {
    return written.hasCompletionCondition()
        ? Optional.of(new Reading(Names.trim(written.completionCondition()),
            context, RepetitionDataRules::ruleProblem))
        : Optional.empty();
  }

  private static Optional<String> ruleProblem(Object value) {
    return value instanceof Boolean
        ? Optional.empty()
        : Optional.of("precisa resultar em verdadeiro ou falso");
  }

  private Optional<ExpressionFinding> findingOf(Reading reading) {
    return isConstant(expressions.check(reading.expression()))
        ? constantFinding(reading)
        : ExpressionFinding.of(expressions, reading.expression(),
            reading.context());
  }

  private static boolean isConstant(Check check) {
    return check instanceof Checked(List<List<String>> references)
        && references.isEmpty();
  }

  private Optional<ExpressionFinding> constantFinding(Reading reading) {
    return switch (expressions.evaluate(reading.expression(), Scope.EMPTY)) {
      case Evaluated(Object value) ->
        reading.problemOf().apply(value).flatMap(RepetitionDataRules::broken);
      case NotEvaluated(String problem) -> broken(problem);
    };
  }

  private static Optional<ExpressionFinding> broken(String problem) {
    return ExpressionFinding.of(new Broken(problem, 0),
        path -> Optional.empty());
  }

  private static ValidationIssue issueOf(String code, Node node, String where,
      ExpressionFinding finding) {
    return ValidationIssue
        .ofNode(code, node.id(),
            node.name() + ": " + where + ": " + finding.text() + ".")
        .withSeverity(finding.severity()).about(NodeField.REPETITION);
  }
}
