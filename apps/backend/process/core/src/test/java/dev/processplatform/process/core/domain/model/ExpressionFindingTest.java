package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class ExpressionFindingTest {

  private static final DataContext EMPTY = new DataContext(List.of(), null,
      null);

  @Test
  void keepsTheWritingErrorOfTheLanguageWithoutTheFinalPeriod() {
    Optional<ExpressionFinding> withPeriod = ExpressionFinding
        .of(broken("Mal escrita."), "x", EMPTY);
    Optional<ExpressionFinding> withoutPeriod = ExpressionFinding
        .of(broken("Mal escrita"), "x", EMPTY);

    assertEquals(new ExpressionFinding(Severity.ERROR, "Mal escrita"),
        withPeriod.get());
    assertEquals(new ExpressionFinding(Severity.ERROR, "Mal escrita"),
        withoutPeriod.get());
  }

  @Test
  void findsNothingInAnExpressionThatReadsNoData() {
    assertEquals(Optional.empty(),
        ExpressionFinding.of(new FakeExpressions(), "1.0 + 2.0", EMPTY));
  }

  @Test
  void theFormExistsOnlyInTheRuleThatShowsAField() {
    assertEquals(
        Optional.of(new ExpressionFinding(Severity.ERROR,
            "\"formulario\" só existe na regra de exibição de um campo; use "
                + "etapas.<bloco>.<dado>")),
        ExpressionFinding.of(new FakeExpressions(), "formulario.tipo",
            EMPTY));
  }

  private static ExpressionEngine broken(String message) {
    return new ExpressionEngine() {

      @Override
      public Evaluation evaluate(String expression, Scope scope) {
        return new NotEvaluated(message);
      }

      @Override
      public Check check(String expression) {
        return new Broken(message, 0);
      }
    };
  }
}
