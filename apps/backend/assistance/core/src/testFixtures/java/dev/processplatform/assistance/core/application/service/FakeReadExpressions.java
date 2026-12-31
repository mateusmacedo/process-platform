package dev.processplatform.assistance.core.application.service;

import java.util.List;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Diz o que uma expressão lê ({@code etapas.<etapa>.<dado>}) e nunca a avalia:
 * a explicação do caminho não recalcula condição.
 */
public final class FakeReadExpressions implements ExpressionEngine {

  private static final Pattern PATH = Pattern
      .compile("etapas\\.(\\w+)\\.(\\w+)");

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    throw new AssertionError("a explicação não avalia: " + expression);
  }

  @Override
  public Check check(String expression) {
    List<List<String>> references = PATH.matcher(expression).results()
        .map(found -> List.of(STEPS_ROOT, found.group(1), found.group(2)))
        .toList();
    return references.isEmpty()
        ? new Broken("expressão sem dado legível", 1)
        : new Checked(references);
  }
}
