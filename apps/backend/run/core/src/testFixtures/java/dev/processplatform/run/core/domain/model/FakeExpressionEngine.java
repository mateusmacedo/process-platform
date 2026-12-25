package dev.processplatform.run.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Expressões que os grafos de teste não usam: só a que lê um campo da mensagem
 * ({@code mensagem.<campo>}) avalia, e toda checagem passa.
 */
public final class FakeExpressionEngine implements ExpressionEngine {

  private static final String MESSAGE_FIELD = MESSAGE_ROOT + ".";

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    if (scope.readsMessage() && expression.startsWith(MESSAGE_FIELD)) {
      Object value = scope.message()
          .get(expression.substring(MESSAGE_FIELD.length()));
      return value == null
          ? new NotEvaluated("a mensagem não traz o campo")
          : new Evaluated(value);
    }
    return new NotEvaluated("sem expressões nos testes");
  }

  @Override
  public Check check(String expression) {
    return new Checked(List.of());
  }
}
