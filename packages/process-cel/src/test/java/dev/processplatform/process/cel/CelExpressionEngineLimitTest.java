package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

class CelExpressionEngineLimitTest {

  private static final String TWELVE_ITEMS_ALL_POSITIVE = "[1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12].all(x, x > 0)";
  private static final Scope EMPTY = Scope.EMPTY;

  @Test
  void keepsTheDefaultEngineWithoutIterationLimit() {
    ExpressionEngine engine = new CelExpressionEngine();

    assertEquals(true, assertInstanceOf(Evaluated.class,
        engine.evaluate(TWELVE_ITEMS_ALL_POSITIVE, EMPTY)).value());
  }

  @Test
  void turnsAnIterationBudgetOverrunIntoANotEvaluatedResult() {
    ExpressionEngine engine = new CelExpressionEngine(5);

    NotEvaluated failure = assertInstanceOf(NotEvaluated.class,
        engine.evaluate(TWELVE_ITEMS_ALL_POSITIVE, EMPTY));

    assertEquals("A expressão excedeu o limite de cálculo.",
        failure.message());
  }

  @Test
  void evaluatesWithinTheIterationBudget() {
    ExpressionEngine engine = new CelExpressionEngine(1000);

    assertEquals(true, assertInstanceOf(Evaluated.class,
        engine.evaluate(TWELVE_ITEMS_ALL_POSITIVE, EMPTY)).value());
  }

  @Test
  void refusesAnExpressionLongerThanTheLimitAsANotEvaluatedResult() {
    ExpressionEngine engine = new CelExpressionEngine(1000);
    String longExpression = "true" + " || true".repeat(
        (CelExpressionEngine.MAX_EXPRESSION_LENGTH / 8) + 1);

    NotEvaluated failure = assertInstanceOf(NotEvaluated.class,
        engine.evaluate(longExpression, EMPTY));

    assertEquals("A expressão passa de 500 caracteres.", failure.message());
  }

  @Test
  void keepsTheDefaultEngineWithoutLengthLimit() {
    ExpressionEngine engine = new CelExpressionEngine();
    String longExpression = "true" + " || true".repeat(100);

    assertEquals(true, assertInstanceOf(Evaluated.class,
        engine.evaluate(longExpression, EMPTY)).value());
  }

  @Test
  void checkRefusesAnExpressionLongerThanTheLimitAsBroken() {
    ExpressionEngine engine = new CelExpressionEngine(1000);
    String longExpression = "true" + " || true".repeat(
        (CelExpressionEngine.MAX_EXPRESSION_LENGTH / 8) + 1);

    assertInstanceOf(ExpressionEngine.Broken.class,
        engine.check(longExpression));
  }

  @Test
  void theFormRuleHasTheSameIterationLimitInEveryEngine() {
    Scope form = Scope.ofForm(Map.of("itens",
        Collections.nCopies(ExpressionEngine.MAX_FORM_RULE_ITERATIONS + 1,
            "a")));

    for (ExpressionEngine engine : List.of(new CelExpressionEngine(),
        new CelExpressionEngine(1_000_000))) {
      NotEvaluated failure = assertInstanceOf(NotEvaluated.class,
          engine.evaluate("formulario.itens.all(i, i == \"a\")", form));

      assertEquals("A expressão excedeu o limite de cálculo.",
          failure.message());
    }
  }

  @Test
  void theFormRuleOverTheIterationLimitIsNotSavedByAnotherAnswer() {
    Scope form = Scope.ofForm(Map.of("itens",
        Collections.nCopies(ExpressionEngine.MAX_FORM_RULE_ITERATIONS + 1,
            "a")));

    for (String rule : List.of(
        "formulario.itens.all(i, i == \"a\") || true",
        "!(formulario.itens.all(i, i == \"a\") && false)")) {
      NotEvaluated failure = assertInstanceOf(NotEvaluated.class,
          new CelExpressionEngine().evaluate(rule, form));

      assertEquals("A expressão excedeu o limite de cálculo.",
          failure.message());
    }
  }

  @Test
  void theFormRuleRunsUpToTheIterationLimit() {
    Scope form = Scope.ofForm(Map.of("itens", Collections
        .nCopies(ExpressionEngine.MAX_FORM_RULE_ITERATIONS, "a")));

    assertEquals(true,
        assertInstanceOf(Evaluated.class, new CelExpressionEngine()
            .evaluate("formulario.itens.all(i, i == \"a\")", form))
            .value());
  }

  @Test
  void theFormRuleDoesNotFollowTheSmallerLimitOfTheEngine() {
    ExpressionEngine engine = new CelExpressionEngine(5);

    assertEquals(true,
        assertInstanceOf(Evaluated.class, engine
            .evaluate(TWELVE_ITEMS_ALL_POSITIVE, Scope.ofForm(Map.of())))
            .value());
  }

  @Test
  void theFormRuleHasTheSameLengthLimitInEveryEngine() {
    String longest = "true"
        + " ".repeat(ExpressionEngine.MAX_FORM_RULE_LENGTH - 4);
    Scope form = Scope.ofForm(Map.of());

    for (ExpressionEngine engine : List.of(new CelExpressionEngine(),
        new CelExpressionEngine(1000))) {
      assertInstanceOf(Evaluated.class, engine.evaluate(longest, form));
      NotEvaluated failure = assertInstanceOf(NotEvaluated.class,
          engine.evaluate(longest + " ", form));

      assertEquals("A expressão passa de 500 caracteres.", failure.message());
    }
  }
}
