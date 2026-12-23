package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.choice;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class FormVisibilityTest {

  private static final String RULE = "regra";

  /** O motor que ninguém deveria chamar num formulário sem regra. */
  private static final ExpressionEngine UNUSED = new ExpressionEngine() {

    @Override
    public Evaluation evaluate(String expression, Scope scope) {
      throw new AssertionError("avaliou " + expression);
    }

    @Override
    public Check check(String expression) {
      throw new AssertionError("conferiu " + expression);
    }
  };

  @Test
  void showsEveryFieldInOrderWithoutEvaluatingWhenThereIsNoRule() {
    List<StepField> fields = List.of(field("a", "text"),
        required("b", "number"), field("c", "text").withVisibleWhen("  "));

    assertEquals(fields, FormVisibility.shown(fields, Map.of(), UNUSED));
  }

  @Test
  void showsTheFieldOnlyWhenItsRuleResultsInTrue() {
    List<StepField> fields = List.of(ruled("yes"), ruled("no"),
        ruled("text"), ruled("broken"));
    ExpressionEngine engine = new ScriptedExpressions().returning("yes", true)
        .returning("no", false).returning("text", "true")
        .failing("broken", "A expressão não pôde ser calculada.");

    assertEquals(List.of("yes"), shownIds(fields, Map.of(), engine));
  }

  @Test
  void evaluatesTheRuleWithoutTheSpacesAroundIt() {
    StepField spaced = field("a", "text").withVisibleWhen(" sim ");
    ExpressionEngine engine = new ScriptedExpressions().returning("sim", true);

    assertEquals(List.of("a"), shownIds(List.of(spaced), Map.of(), engine));
  }

  @Test
  void theRuleReadsOnlyTheFormEvenWithoutAnyAnswer() {
    List<ExpressionEngine.Scope> scopes = new ArrayList<>();

    FormVisibility.shown(List.of(ruled(RULE)), Map.of(RULE, "x"),
        recording(scopes));

    assertEquals(List.of(ExpressionEngine.Scope.ofForm(Map.of())), scopes);
  }

  @Test
  void theRuleReadsTheEarlierAnswersByKeyAsTheRunReadsThem() {
    List<StepField> fields = List.of(field("f-1", "text").withKey("setor"),
        field("f-2", "number").withKey("valor"),
        field("total", "number"), field("prazo", "date"),
        list("itens", "number"), choice("tipo", "PF", "PJ"), ruled(RULE),
        field("depois", "text"));
    Map<String, Object> values = new HashMap<>(Map.of("f-1", " Compras ",
        "f-2", "1500", "total", new BigDecimal("2.50"), "prazo", "2026-12-24",
        "itens", List.of("10", 20), "tipo", "PJ", "depois", "x"));

    assertEquals(Map.of("setor", "Compras", "valor", 1500.0, "total", 2.5,
        "prazo", "2026-12-24", "itens", List.of(10.0, 20.0), "tipo", "PJ"),
        answersReadBy(fields, values));
  }

  @Test
  void blankEmptyAndInvalidAnswersAreAbsentForTheRule() {
    List<StepField> fields = List.of(field("texto", "text"),
        field("valor", "number"), choice("tipo", "PF"),
        list("itens", "text"), field("aceite", "checkbox"),
        field("sem", "text"), ruled(RULE));
    Map<String, Object> values = Map.of("texto", "  ", "valor", "dez",
        "tipo", "Outro", "itens", List.of(), "aceite", "true");

    assertEquals(Map.of(), answersReadBy(fields, values));
  }

  @Test
  void aBoxAnswersFalseUntilItIsCheckedEvenWhenItIsRequired() {
    List<StepField> fields = List.of(field("sem_toque", "checkbox"),
        field("desmarcada", "checkbox"), required("cobrada", "checkbox"),
        required("marcada", "checkbox"), ruled(RULE));

    assertEquals(
        Map.of("sem_toque", false, "desmarcada", false, "cobrada", false,
            "marcada", true),
        answersReadBy(fields, Map.of("desmarcada", false, "cobrada", false,
            "marcada", true)));
  }

  @Test
  void theAnswerOfAHiddenFieldIsAbsentForTheNextOnes() {
    List<StepField> fields = List.of(
        field("oculto", "checkbox").withVisibleWhen("nunca"), ruled(RULE));

    assertEquals(Map.of(), answersReadBy(fields, Map.of("oculto", true)));
  }

  @Test
  void asksForTheEngine() {
    List<StepField> fields = List.of(field("a", "text"));
    Map<String, Object> values = Map.of();

    assertThrows(NullPointerException.class,
        () -> FormVisibility.shown(fields, values, null));
  }

  /** O campo de texto com o id e a regra iguais. */
  private static StepField ruled(String rule) {
    return field(rule, "text").withVisibleWhen(rule);
  }

  private static List<String> shownIds(List<StepField> fields,
      Map<String, Object> values, ExpressionEngine engine) {
    return FormVisibility.shown(fields, values, engine).stream()
        .map(StepField::id).toList();
  }

  private static Map<String, Object> answersReadBy(List<StepField> fields,
      Map<String, Object> values) {
    List<ExpressionEngine.Scope> scopes = new ArrayList<>();
    FormVisibility.shown(fields, values, recording(scopes));
    return scopes.get(0).form();
  }

  private static ExpressionEngine recording(
      List<ExpressionEngine.Scope> scopes) {
    return new ScriptedExpressions().computing(RULE, scope -> {
      scopes.add(scope);
      return new ExpressionEngine.Evaluated(true);
    });
  }
}
