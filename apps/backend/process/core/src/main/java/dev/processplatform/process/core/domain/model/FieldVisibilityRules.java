package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A regra que mostra cada campo do formulário (ADR 0019): ela só lê os campos
 * anteriores do mesmo formulário, pela chave de cada um, e tem tamanho
 * máximo.
 *
 * <p>
 * WHY: cada problema aqui é erro, e não aviso: na execução, a regra que falha
 * só oculta o campo, sem avisar ninguém.
 */
final class FieldVisibilityRules {

  private static final String CODE = "field-visibility";
  private static final String FORM = ExpressionEngine.FORM_ROOT;
  private static final String READING = FORM + ".<campo>";
  private static final int MAX_LENGTH = ExpressionEngine.MAX_FORM_RULE_LENGTH;

  private final ExpressionEngine expressions;

  FieldVisibilityRules(ExpressionEngine expressions) {
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  /** Um problema por campo, o primeiro da regra dele. */
  List<ValidationIssue> of(Node node) {
    if (!node.type().hasStepFields()) {
      return List.of();
    }
    List<StepField> fields = node.data().fields();
    Map<String, Integer> places = placesByKey(fields);
    ChoiceOptions choices = ChoiceOptions.ofForm(expressions, fields);
    List<ValidationIssue> issues = new ArrayList<>();
    for (int place = 0; place < fields.size(); place++) {
      StepField field = fields.get(place);
      if (field.hasVisibilityRule()) {
        String where = "a regra de exibição do campo "
            + field.nameAt(place + 1);
        findingOf(Names.trim(field.visibleWhen()), fields, places, place,
            choices)
            .map(finding -> issue(finding.codeOr(CODE), node, field,
                where + ": " + finding.text()))
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  private Optional<ExpressionFinding> findingOf(String rule,
      List<StepField> fields, Map<String, Integer> places, int place,
      ChoiceOptions choices) {
    if (rule.length() > MAX_LENGTH) {
      return ExpressionFinding.error("a expressão passa de " + MAX_LENGTH
          + " caracteres; use uma condição menor");
    }
    return ExpressionFinding.of(expressions.checkFormRule(rule),
        path -> referenceFinding(path, fields, places, place), choices);
  }

  private static Optional<ExpressionFinding> referenceFinding(
      List<String> path, List<StepField> fields, Map<String, Integer> places,
      int place) {
    String root = path.get(0);
    if (!FORM.equals(root)) {
      return ExpressionFinding.error("\"" + root + "\" não pode ser lido "
          + "aqui; leia um campo anterior do formulário como " + READING);
    }
    if (path.size() < 2) {
      return ExpressionFinding
          .error("leia um campo do formulário como " + READING);
    }
    Integer read = places.get(path.get(1));
    if (read == null) {
      return ExpressionFinding.error("o formulário não tem o campo \""
          + path.get(1) + "\"; use a chave de um campo anterior");
    }
    if (read == place) {
      return ExpressionFinding.error(
          "a regra não pode ler o próprio campo; use um campo anterior");
    }
    if (read > place) {
      return ExpressionFinding.error("o campo "
          + fields.get(read).nameAt(read + 1) + " vem depois; use um campo "
          + "anterior ou mude a ordem dos campos");
    }
    return Optional.empty();
  }

  /** A posição de cada campo, pela chave que a execução dá a ele. */
  private static Map<String, Integer> placesByKey(List<StepField> fields) {
    Map<String, String> keys = OfferedStep.fieldKeys(fields);
    Map<String, Integer> places = new HashMap<>();
    for (int place = 0; place < fields.size(); place++) {
      places.put(keys.get(fields.get(place).id()), place);
    }
    return places;
  }

  private static ValidationIssue issue(String code, Node node, StepField field,
      String text) {
    return ValidationIssue.ofNodeItem(code, node.id(), field.id(),
        node.name() + ": " + text + ".").about(NodeField.FIELDS);
  }
}
