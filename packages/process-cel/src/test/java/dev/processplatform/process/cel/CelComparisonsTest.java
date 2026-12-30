package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Check;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Comparison;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Operator;

class CelComparisonsTest {

  private static final String REASON = "etapas.pedido.motivo";
  private static final String ROW_REASON = "etapas.pedido.itens.motivo";

  private final ExpressionEngine engine = new CelExpressionEngine();

  private static Comparison comparison(String path, Operator operator,
      String... literals) {
    return new Comparison(path, operator, Arrays.asList(literals));
  }

  private static List<Comparison> comparisonsOf(Check check) {
    return assertInstanceOf(Checked.class, check).comparisons();
  }

  private List<Comparison> comparisonsOf(String expression) {
    return comparisonsOf(engine.check(expression));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
      "etapas.pedido.motivo == \"Atraso\" | EQUALS",
      "\"Atraso\" == etapas.pedido.motivo | EQUALS",
      "etapas.pedido.motivo != \"Atraso\" | NOT_EQUALS",
      "\"Atraso\" != etapas.pedido.motivo | NOT_EQUALS",
      "etapas.pedido.motivo.startsWith(\"Atraso\") | STARTS_WITH",
      "etapas.pedido.motivo.endsWith(\"Atraso\") | ENDS_WITH",
      "etapas.pedido.motivo.contains(\"Atraso\") | CONTAINS",
      "etapas.pedido.motivo.matches(\"Atraso\") | MATCHES",
      "matches(etapas.pedido.motivo, \"Atraso\") | MATCHES"})
  void readsTheTextComparedByEachOperator(String expression,
      Operator operator) {
    assertEquals(List.of(comparison(REASON, operator, "Atraso")),
        comparisonsOf(expression));
  }

  @Test
  void readsEveryTextOfAListInTheWrittenOrder() {
    assertEquals(
        List.of(comparison(REASON, Operator.IN, "Atraso", "Defeito")),
        comparisonsOf("etapas.pedido.motivo in [\"Atraso\", \"Defeito\"]"));
  }

  @Test
  void keepsTheTextAsTheExpressionMeansIt() {
    assertEquals(
        List.of(comparison(REASON, Operator.EQUALS, "Não \"urgente\" \\ já")),
        comparisonsOf(
            "etapas.pedido.motivo == \"Não \\\"urgente\\\" \\\\ já\""));
    assertEquals(List.of(comparison(REASON, Operator.EQUALS, "Devolução")),
        comparisonsOf("etapas.pedido.motivo == 'Devolução'"));
  }

  @Test
  void readsEveryComparisonOfACompoundExpression() {
    assertEquals(
        List.of(comparison(REASON, Operator.EQUALS, "Atraso"),
            comparison("entrada.canal", Operator.NOT_EQUALS, "Loja")),
        comparisonsOf("!(etapas.pedido.motivo == \"Atraso\")"
            + " || (entrada.canal != \"Loja\" ? true : false)"));
  }

  @Test
  void readsTheComparisonWrittenInsideAListAndAMap() {
    assertEquals(List.of(comparison(REASON, Operator.EQUALS, "Atraso")),
        comparisonsOf("[etapas.pedido.motivo == \"Atraso\"]"));
    assertEquals(List.of(comparison(REASON, Operator.EQUALS, "Atraso")),
        comparisonsOf("{\"late\": etapas.pedido.motivo == \"Atraso\"}"));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "etapas.pedido.itens.all(i, i.motivo == \"Atraso\")",
      "etapas.pedido.itens.exists(i, i.motivo == \"Atraso\")",
      "etapas.pedido.itens.filter(i, i.motivo == \"Atraso\").size() > 0",
      "etapas.pedido.itens.map(i, i.motivo == \"Atraso\").size() > 0"})
  void namesTheSubfieldByThePathOfTheGroup(String expression) {
    assertEquals(List.of(comparison(ROW_REASON, Operator.EQUALS, "Atraso")),
        comparisonsOf(expression));
  }

  @Test
  void namesTheSubfieldOfAGroupOfTheForm() {
    assertEquals(
        List.of(comparison("formulario.itens.motivo", Operator.EQUALS,
            "Atraso")),
        comparisonsOf(engine.checkFormRule(
            "formulario.itens.exists(i, i.motivo == \"Atraso\")")));
  }

  @Test
  void followsTheListThatAFilterGivesBack() {
    assertEquals(
        List.of(comparison(ROW_REASON, Operator.EQUALS, "Atraso"),
            comparison(ROW_REASON, Operator.EQUALS, "Defeito")),
        comparisonsOf("etapas.pedido.itens.filter(i, i.motivo == \"Atraso\")"
            + ".exists(j, j.motivo == \"Defeito\")"));
  }

  @Test
  void followsTheNameThatABindGivesToAData() {
    assertEquals(List.of(comparison(REASON, Operator.EQUALS, "Atraso")),
        comparisonsOf(engine.checkScript("{\"atrasado\": cel.bind(m,"
            + " etapas.pedido.motivo, m == \"Atraso\")}")));
  }

  @Test
  void leavesOutTheLooseItemOfAList() {
    assertEquals(List.of(), comparisonsOf(
        "etapas.pedido.nomes.exists(t, t == \"Atraso\")"));
  }

  @Test
  void readsTheComparisonsOfAScript() {
    assertEquals(List.of(comparison(REASON, Operator.EQUALS, "Atraso")),
        comparisonsOf(engine.checkScript(
            "{\"atrasado\": etapas.pedido.motivo == \"Atraso\"}")));
  }

  @Test
  void readsTheComparisonsOfAMessagePath() {
    assertEquals(
        List.of(comparison("mensagem.tipo", Operator.EQUALS, "Venda")),
        comparisonsOf(engine
            .checkMessagePath("mensagem.tipo == \"Venda\" ? \"a\" : \"b\"")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"etapas.pedido.motivo",
      "etapas.pedido.motivo == entrada.motivo",
      "etapas.pedido.motivo != entrada.motivo",
      "etapas.pedido.motivo == \"Atra\" + \"so\"",
      "etapas.pedido.motivo + \"x\" == \"Atrasox\"",
      "string(etapas.pedido.motivo) == \"Atraso\"",
      "etapas.pedido.motivo in entrada.motivos",
      "\"Atraso\" in etapas.pedido.motivos",
      "etapas.pedido.motivo.startsWith(entrada.prefixo)",
      "\"Atraso\".startsWith(etapas.pedido.motivo)",
      "etapas.pedido.total == 10",
      "\"Atraso\" == \"Atraso\"",
      "[\"a\"].exists(x, x == \"a\")"})
  void leavesOutWhatDoesNotCompareADataWithAWrittenText(String expression) {
    assertEquals(List.of(), comparisonsOf(expression));
  }
}
