package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.Names;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A regra que mostra cada campo do formulário (ADR 0019): ela só lê os campos
 * anteriores do mesmo formulário, pela chave de cada um, e tem tamanho máximo.
 * A regra de um subcampo lê os campos anteriores ao grupo em
 * {@code formulario} e os subcampos anteriores da mesma linha em
 * {@code linha}.
 *
 * <p>
 * WHY: cada problema aqui é erro, e não aviso: na execução, a regra que falha
 * só oculta o campo, sem avisar ninguém.
 */
final class FieldVisibilityRules {

  private static final String CODE = "field-visibility";
  private static final String FORM = ExpressionEngine.FORM_ROOT;
  private static final String READING = FORM + ".<campo>";
  private static final String ROW = ExpressionEngine.ROW_ROOT;
  private static final String READING_ROW = ROW + ".<campo>";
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
      int at = place;
      if (field.hasVisibilityRule()) {
        String where = "a regra de exibição do campo "
            + field.nameAt(place + 1);
        findingOf(field,
            path -> referenceFinding(path, fields, places, at), choices)
            .map(finding -> issue(finding.codeOr(CODE), node, field,
                where + ": " + finding.text()))
            .ifPresent(issues::add);
      }
      if (field.isGroup()) {
        issues.addAll(ofSubfields(node, fields, places, place));
      }
    }
    return issues;
  }

  private List<ValidationIssue> ofSubfields(Node node, List<StepField> fields,
      Map<String, Integer> places, int groupPlace) {
    StepField group = fields.get(groupPlace);
    List<StepField> subfields = group.subfields();
    Map<String, String> keys = OfferedStep.subfieldKeys(subfields);
    Map<String, Integer> rowPlaces = new HashMap<>();
    for (int place = 0; place < subfields.size(); place++) {
      rowPlaces.put(keys.get(subfields.get(place).id()), place);
    }
    ChoiceOptions choices = ChoiceOptions.ofRow(expressions, fields,
        subfields);
    List<ValidationIssue> issues = new ArrayList<>();
    for (int place = 0; place < subfields.size(); place++) {
      StepField subfield = subfields.get(place);
      int at = place;
      if (subfield.hasVisibilityRule()) {
        String where = "a regra de exibição do subcampo "
            + subfield.nameAt(place + 1) + " do grupo "
            + group.nameAt(groupPlace + 1);
        findingOf(subfield,
            path -> ROW.equals(path.get(0))
                ? rowFinding(path, subfields, rowPlaces, at)
                : outerFinding(path, fields, places, groupPlace),
            choices)
            .map(finding -> issue(finding.codeOr(CODE), node, subfield,
                where + ": " + finding.text()))
            .ifPresent(issues::add);
      }
    }
    return issues;
  }

  private Optional<ExpressionFinding> findingOf(StepField field,
      Function<List<String>, Optional<ExpressionFinding>> references,
      ChoiceOptions choices) {
    String rule = Names.trim(field.visibleWhen());
    if (rule.length() > MAX_LENGTH) {
      return ExpressionFinding.error("a expressão passa de " + MAX_LENGTH
          + " caracteres; use uma condição menor");
    }
    return ExpressionFinding.of(expressions.checkFormRule(rule), references,
        choices);
  }

  private static Optional<ExpressionFinding> outerFinding(List<String> path,
      List<StepField> fields, Map<String, Integer> places, int groupPlace) {
    if (path.size() >= 2 && FORM.equals(path.get(0))
        && Integer.valueOf(groupPlace).equals(places.get(path.get(1)))) {
      return ExpressionFinding.error("a regra não pode ler o próprio grupo; "
          + "leia um subcampo anterior como " + READING_ROW);
    }
    return referenceFinding(path, fields, places, groupPlace);
  }

  private static Optional<ExpressionFinding> rowFinding(List<String> path,
      List<StepField> subfields, Map<String, Integer> places, int place) {
    if (path.size() < 2) {
      return ExpressionFinding
          .error("leia um subcampo da linha como " + READING_ROW);
    }
    Integer read = places.get(path.get(1));
    if (read == null) {
      return ExpressionFinding.error("o grupo não tem o subcampo \""
          + path.get(1) + "\"; use a chave de um subcampo anterior");
    }
    if (read >= place) {
      return ExpressionFinding.error("a regra só lê os subcampos anteriores "
          + "da mesma linha");
    }
    return Optional.empty();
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
