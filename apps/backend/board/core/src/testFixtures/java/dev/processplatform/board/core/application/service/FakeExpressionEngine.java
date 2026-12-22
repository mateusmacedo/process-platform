package dev.processplatform.board.core.application.service;

import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Um motor de faz de conta para os testes do núcleo: aceita tudo, exceto o
 * texto {@code quebrada}, e calcula só três condições. O CEL de verdade é
 * testado na lib {@code process-cel}.
 */
public class FakeExpressionEngine implements ExpressionEngine {

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    return switch (expression) {
      case "verdadeiro" -> new Evaluated(Boolean.TRUE);
      case "falso" -> new Evaluated(Boolean.FALSE);
      case "texto" -> new Evaluated("não é verdadeiro ou falso");
      default -> new NotEvaluated("não calculado no teste");
    };
  }

  @Override
  public Check check(String expression) {
    if (expression.contains("quebrada")) {
      return new Broken("expressão quebrada no teste", 1);
    }
    return new Checked(List.of(List.of("entrada", "evento", "tipo")));
  }
}
