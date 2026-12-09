package dev.playground.process.core.domain.model;

import dev.playground.process.core.domain.port.out.ExpressionEngine;
import dev.playground.process.core.domain.port.out.ExpressionEngine.Evaluated;
import dev.playground.process.core.domain.port.out.ExpressionEngine.Evaluation;
import dev.playground.process.core.domain.port.out.ExpressionEngine.Scope;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * As expressões na execução, como o {@code expression.ts} do painel: o que
 * uma expressão do nível enxerga e o resultado que uma condição e um dado
 * calculado precisam ter.
 */
final class RunExpressions {

  static final String NOT_A_CONDITION = "A condição precisa resultar em "
      + "verdadeiro ou falso.";
  static final String NOT_A_VALUE = "A expressão precisa resultar em texto, "
      + "número ou verdadeiro/falso.";

  private RunExpressions() {
  }

  /** O resultado de uma expressão: o valor ou o motivo de não ter um. */
  record Computed(Object value, String problem) {

    static Computed of(Object value) {
      return new Computed(value, null);
    }

    static Computed failed(String problem) {
      return new Computed(null, problem);
    }

    boolean ok() {
      return problem == null;
    }
  }

  /**
   * Os dados que uma expressão do nível enxerga: só as etapas do próprio
   * nível que já deixaram dados, pela chave, e as entradas do subprocesso
   * dono do nível. O que está dentro de um subprocesso chega ao nível de
   * fora pelas saídas dele.
   */
  static Scope scopeOf(RunLevel level, String scope,
      Map<String, RunStepData> data) {
    Map<String, Map<String, Object>> steps = new LinkedHashMap<>();
    for (RunStep step : level.steps()) {
      RunStepData stepData = data.get(RunRefs.of(scope, step.id()));
      if (stepData != null) {
        steps.put(step.dataKey(), stepData.offered());
      }
    }
    RunStepData owner = scope == null ? null : data.get(scope);
    Map<String, Object> input = owner == null ? Map.of() : owner.inputs();
    return new Scope(steps, input);
  }

  /** Uma condição: só verdadeiro ou falso servem de resultado. */
  static Computed rule(ExpressionEngine engine, String expression,
      Scope scope) {
    Evaluation evaluation = engine.evaluate(expression, scope);
    if (!(evaluation instanceof Evaluated evaluated)) {
      return Computed.failed(problemOf(evaluation));
    }
    if (evaluated.value() instanceof Boolean met) {
      return Computed.of(met);
    }
    return Computed.failed(NOT_A_CONDITION);
  }

  /** Um dado calculado: texto, número finito ou verdadeiro/falso. */
  static Computed value(ExpressionEngine engine, String expression,
      Scope scope) {
    Evaluation evaluation = engine.evaluate(expression, scope);
    if (!(evaluation instanceof Evaluated evaluated)) {
      return Computed.failed(problemOf(evaluation));
    }
    Object value = evaluated.value();
    if (value instanceof String || value instanceof Boolean) {
      return Computed.of(value);
    }
    if (value instanceof Number number
        && Double.isFinite(number.doubleValue())) {
      return Computed.of(number.doubleValue());
    }
    return Computed.failed(NOT_A_VALUE);
  }

  private static String problemOf(Evaluation evaluation) {
    return ((ExpressionEngine.NotEvaluated) evaluation).message();
  }
}
