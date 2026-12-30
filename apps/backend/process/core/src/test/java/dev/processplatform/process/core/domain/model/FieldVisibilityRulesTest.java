package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class FieldVisibilityRulesTest {

  private static final StepField TYPE = StepField.of("f1", "Tipo", "text")
      .withKey("tipo");
  private static final StepField DOCUMENT = StepField.of("f2", "CNPJ",
      "text");
  private static final StepField LAST = StepField.of("f3", "", "text");

  private final FieldVisibilityRules rules = new FieldVisibilityRules(
      new FakeExpressions());

  @Test
  void acceptsARuleThatReadsEarlierFieldsByTheWrittenOrSuggestedKey() {
    assertEquals(List.of(), issuesOf(TYPE,
        DOCUMENT.withVisibleWhen(" formulario.tipo == \"PJ\" "),
        LAST.withVisibleWhen("formulario.tipo != formulario.cnpj")));
  }

  @Test
  void acceptsARuleThatReadsNothing() {
    assertEquals(List.of(), issuesOf(TYPE.withVisibleWhen("true")));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      formulario.tipo >| A expressão tem um erro de escrita perto da posição 17
      etapas.pedido.valor| "etapas" não pode ser lido aqui; leia um campo \
      anterior do formulário como formulario.<campo>
      entrada.valor| "entrada" não pode ser lido aqui; leia um campo \
      anterior do formulário como formulario.<campo>
      tipo| "tipo" não pode ser lido aqui; leia um campo anterior do \
      formulário como formulario.<campo>
      formulario| leia um campo do formulário como formulario.<campo>
      formulario.nada| o formulário não tem o campo "nada"; use a chave de \
      um campo anterior
      formulario.f1| o formulário não tem o campo "f1"; use a chave de um \
      campo anterior
      formulario.cnpj| a regra não pode ler o próprio campo; use um campo \
      anterior
      formulario.campo_3| o campo Campo 3 vem depois; use um campo anterior ou \
      mude a ordem dos campos
      """, quoteCharacter = '`')
  void refusesTheRuleAndSaysWhatToDo(String rule, String reason) {
    List<ValidationIssue> issues = issuesOf(TYPE,
        DOCUMENT.withVisibleWhen(rule), LAST);

    assertEquals(1, issues.size());
    ValidationIssue issue = issues.get(0);
    assertEquals("field-visibility:h:f2", issue.key());
    assertEquals("h: a regra de exibição do campo CNPJ: " + reason + ".",
        issue.message());
    assertEquals("fields", issue.field());
    assertTrue(issue.isError());
  }

  @Test
  void refusesWhatOnlyTheOtherExpressionsAccept() {
    assertEquals(
        "h: a regra de exibição do campo CNPJ: A regra não aceita a "
            + "conversão.",
        issuesOf(TYPE,
            DOCUMENT.withVisibleWhen("string(formulario.tipo) == \"1\""))
            .get(0).message());
  }

  @Test
  void refusesARuleLongerThanTheLimitWithoutTheSpacesAround() {
    int limit = ExpressionEngine.MAX_FORM_RULE_LENGTH;
    String longest = "true" + " ".repeat(limit - 8) + "true";

    assertEquals(List.of(),
        issuesOf(TYPE.withVisibleWhen("  " + longest + "  ")));
    assertEquals(
        "h: a regra de exibição do campo Tipo: a expressão passa de 500 "
            + "caracteres; use uma condição menor.",
        issuesOf(TYPE.withVisibleWhen(longest + "x")).get(0).message());
  }

  @Test
  void reportsOnlyTheFirstProblemOfEachField() {
    List<ValidationIssue> issues = issuesOf(
        TYPE.withVisibleWhen("formulario.a && formulario.b"), DOCUMENT,
        LAST.withVisibleWhen("etapas"));

    List<String> keys = new ArrayList<>();
    issues.forEach(issue -> keys.add(issue.key()));
    assertEquals(List.of("field-visibility:h:f1", "field-visibility:h:f3"),
        keys);
    assertTrue(issues.get(1).message()
        .startsWith("h: a regra de exibição do campo Campo 3: "));
  }

  private static final StepField ROW_TYPE = StepField.of("s1", "Tipo", "text");

  private static StepField members(StepField... subfields) {
    return StepField.of("g", "Sócios", StepField.GROUP)
        .withFields(List.of(subfields));
  }

  private static StepField quota(String rule) {
    return StepField.of("s2", "Cota", "text").withVisibleWhen(rule);
  }

  @Test
  void acceptsARowRuleThatReadsEarlierSubfieldsAndEarlierFields() {
    assertEquals(List.of(), issuesOf(TYPE, members(ROW_TYPE,
        quota("linha.tipo == formulario.tipo"))));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      linha.cota| a regra só lê os subcampos anteriores da mesma linha
      linha.observacao| a regra só lê os subcampos anteriores da mesma linha
      linha.nada| o grupo não tem o subcampo "nada"; use a chave de um \
      subcampo anterior
      linha| leia um subcampo da linha como linha.<campo>
      formulario.socios| a regra não pode ler o próprio grupo; leia um \
      subcampo anterior como linha.<campo>
      formulario.cnpj| o campo CNPJ vem depois; use um campo anterior ou \
      mude a ordem dos campos
      """, quoteCharacter = '`')
  void refusesTheRowRuleAndSaysWhatToDo(String rule, String reason) {
    List<ValidationIssue> issues = issuesOf(TYPE,
        members(ROW_TYPE, quota(rule),
            StepField.of("s3", "Observação", "text")),
        DOCUMENT);

    assertEquals(1, issues.size(), issues.toString());
    assertEquals("field-visibility:h:s2", issues.get(0).key());
    assertEquals("h: a regra de exibição do subcampo Cota do grupo Sócios: "
        + reason + ".", issues.get(0).message());
  }

  private List<ValidationIssue> issuesOf(StepField... fields) {
    Node form = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(fields));
    return rules.of(form);
  }
}
