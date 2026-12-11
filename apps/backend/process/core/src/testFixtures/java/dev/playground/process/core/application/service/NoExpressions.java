package dev.playground.process.core.application.service;

import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import java.util.List;

/** Um motor de expressões que aceita qualquer texto e não calcula nada. */
public final class NoExpressions implements ExpressionEngine {

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    return new NotEvaluated("sem motor de expressões");
  }

  @Override
  public Check check(String expression) {
    return new Checked(List.of());
  }
}
