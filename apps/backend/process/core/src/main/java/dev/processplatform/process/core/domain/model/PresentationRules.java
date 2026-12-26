package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.TaskPresentation;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O que a pessoa lê na tarefa humana e na aprovação: as expressões do assunto e
 * da prioridade com que ela abre e o tamanho das instruções e do resultado
 * esperado.
 *
 * <p>
 * NOTE: a expressão que não lê dado nenhum tem sempre o mesmo resultado, e por
 * isso o tipo dele se confere aqui. O da que lê dado só se conhece na
 * execução, em que a tarefa abre com o padrão quando ele não serve.
 */
final class PresentationRules {

  private static final Set<NodeKind> PRESENTED = Set.of(NodeKind.HUMAN_TASK,
      NodeKind.APPROVAL);
  private static final Rule SUBJECT = new Rule(NodeField.SUBJECT,
      "subject-expression", "o assunto", TaskPresentation::subjectProblem);
  private static final Rule PRIORITY = new Rule(NodeField.PRIORITY,
      "priority-expression", "a prioridade",
      TaskPresentation::priorityProblem);

  /** WHY: os textos vão na mensagem da tarefa, e a fila aceita 256 KiB. */
  private static final List<Limit> LIMITS = List.of(
      new Limit(NodeField.INSTRUCTIONS, "instructions-too-long",
          "as instruções passam", 5000),
      new Limit(NodeField.EXPECTED_RESULT, "expected-result-too-long",
          "o resultado esperado passa", 1000));

  private final ExpressionEngine expressions;

  /** Até quantos caracteres um texto da tarefa pode ter. */
  private record Limit(NodeField field, String code, String excess, int max) {
  }

  /** Um campo com expressão e por que um resultado não serve nele. */
  private record Rule(NodeField field, String code, String where,
      Function<Object, Optional<String>> problemOf) {
  }

  PresentationRules(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  /** No máximo um problema por campo. */
  List<ValidationIssue> of(Node node, DataContext context) {
    if (!PRESENTED.contains(node.kind())) {
      return List.of();
    }
    List<ValidationIssue> issues = new ArrayList<>();
    issueOf(SUBJECT, node, context).ifPresent(issues::add);
    issueOf(PRIORITY, node, context).ifPresent(issues::add);
    LIMITS.forEach(limit -> excessOf(limit, node).ifPresent(issues::add));
    return issues;
  }

  private static Optional<ValidationIssue> excessOf(Limit limit, Node node) {
    String text = node.data().text(limit.field());
    if (Names.isBlank(text) || Names.trim(text).length() <= limit.max()) {
      return Optional.empty();
    }
    return Optional.of(ValidationIssue
        .ofNode(limit.code(), node.id(), node.name() + ": " + limit.excess()
            + " de " + limit.max() + " caracteres.")
        .about(limit.field()));
  }

  private Optional<ValidationIssue> issueOf(Rule rule, Node node,
      DataContext context) {
    String expression = node.data().text(rule.field());
    if (Names.isBlank(expression)) {
      return Optional.empty();
    }
    return ExpressionFinding
        .ofResult(expressions, Names.trim(expression), context,
            rule.problemOf())
        .map(finding -> ValidationIssue
            .ofNode(rule.code(), node.id(), node.name() + ": " + rule.where()
                + ": " + finding.text() + ".")
            .withSeverity(finding.severity()).about(rule.field()));
  }
}
