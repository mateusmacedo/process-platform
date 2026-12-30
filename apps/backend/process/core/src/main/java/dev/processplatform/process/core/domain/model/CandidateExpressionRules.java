package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * As expressões dos candidatos da tarefa humana e da aprovação: a que diz quem
 * é o candidato e a que diz a pessoa do recorte por unidade.
 *
 * <p>
 * NOTE: o candidato fora da forma já é um problema em {@link CandidateRules} e
 * fica de fora. O item do problema é o lugar do candidato na lista, a partir de
 * 1: ele não tem id próprio.
 */
final class CandidateExpressionRules {

  private static final Rule WHO = new Rule("candidate-expression",
      "a expressão", CandidateLookup::valuesProblem);
  private static final Rule UNIT = new Rule("candidate-unit",
      "a pessoa da unidade", CandidateLookup::personProblem);

  private final ExpressionEngine expressions;

  /** Uma das expressões do candidato e por que um resultado não serve nela. */
  private record Rule(String code, String where,
      Function<Object, Optional<String>> problemOf) {
  }

  CandidateExpressionRules(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  /** No máximo um problema por expressão. */
  List<ValidationIssue> of(Node node, DataContext context) {
    if (!NodeTypes.of(node.kind()).uses(NodeField.CANDIDATES)) {
      return List.of();
    }
    DataContext readable = context.forCandidatesOf(node);
    List<ValidationIssue> issues = new ArrayList<>();
    int position = 0;
    for (Candidate candidate : node.data().candidates()) {
      position++;
      if (candidate.isValid()) {
        issueOf(WHO, node, position, candidate.expression(), readable)
            .ifPresent(issues::add);
        issueOf(UNIT, node, position, candidate.sameUnitAs(), readable)
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  private Optional<ValidationIssue> issueOf(Rule rule, Node node,
      int position, String expression, DataContext context) {
    if (expression == null) {
      return Optional.empty();
    }
    return ExpressionFinding
        .ofResult(expressions, Names.trim(expression), context,
            rule.problemOf())
        .map(finding -> ValidationIssue
            .ofNodeItem(finding.codeOr(rule.code()), node.id(),
                String.valueOf(position),
                node.name() + ": " + rule.where() + " do " + position
                    + "º candidato: " + finding.text() + ".")
            .withSeverity(finding.severity()).about(NodeField.CANDIDATES));
  }
}
