package dev.processplatform.process.core.application.service;

import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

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
