package dev.processplatform.run.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Expressões que os grafos de teste não usam: nenhuma avalia, e toda
 * checagem passa.
 */
public final class FakeExpressionEngine implements ExpressionEngine {

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    return new NotEvaluated("sem expressões nos testes");
  }

  @Override
  public Check check(String expression) {
    return new Checked(List.of());
  }
}
