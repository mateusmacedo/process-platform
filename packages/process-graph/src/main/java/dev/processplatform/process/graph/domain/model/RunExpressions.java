package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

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
  static final String NOT_STRUCTURED = "A expressão precisa resultar no objeto "
      + "ou na lista que o campo pede.";
  static final String NOT_A_LIST = "A expressão precisa resultar em uma "
      + "lista de textos ou números.";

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
   * dono do nível ou, na raiz, as da chamada. O que está dentro de um subprocesso chega ao nível de
   * fora pelas saídas dele.
   */
  static Scope scopeOf(RunLevel level, String scope,
      Map<String, RunStepData> data) {
    Map<String, Map<String, Object>> steps = new LinkedHashMap<>();
    for (RunStep step : level.steps()) {
      RunStepData stepData = data.get(RunRefs.of(scope, step.id()));
      if (stepData != null) {
        steps.put(step.dataKey(), stepData.offered());
        addCaptured(steps, step.captures(), stepData);
      }
      for (RunStep.Boundary boundary : step.boundaries()) {
        addCaptured(steps, boundary.captures(),
            data.get(RunRefs.of(scope, boundary.id())));
      }
    }
    return new Scope(steps, inputsOf(level, scope, data));
  }

  /** Na raiz, as da chamada; no canvas de um subprocesso, as dele. */
  private static Map<String, Object> inputsOf(RunLevel level, String scope,
      Map<String, RunStepData> data) {
    if (scope == null) {
      return level.inputs();
    }
    RunStepData owner = data.get(scope);
    return owner == null ? Map.of() : owner.inputs();
  }

  /**
   * O que a borda ou a espera capturou, guardado como
   * {@code <chave>.<campo>}, lido como {@code etapas.<chave>.<campo>}.
   */
  private static void addCaptured(Map<String, Map<String, Object>> steps,
      List<RunStep.Catch> catches, RunStepData captured) {
    if (captured == null) {
      return;
    }
    for (RunStep.Catch caught : catches) {
      if (caught.key() == null) {
        continue;
      }
      String prefix = caught.key() + ".";
      Map<String, Object> values = new LinkedHashMap<>();
      captured.values().forEach((name, value) -> {
        if (name.startsWith(prefix)) {
          values.put(name.substring(prefix.length()), value);
        }
      });
      if (!values.isEmpty()) {
        steps.put(caught.key(), values);
      }
    }
  }

  /** Uma condição: só verdadeiro ou falso servem de resultado. */
  static Computed rule(ExpressionEngine engine, String expression,
      Scope scope) {
    return switch (engine.evaluate(expression, scope)) {
      case Evaluated(Object value) -> asCondition(value);
      case NotEvaluated(String problem) -> Computed.failed(problem);
    };
  }

  /** Um dado calculado: texto, número finito ou verdadeiro/falso. */
  static Computed value(ExpressionEngine engine, String expression,
      Scope scope) {
    return switch (engine.evaluate(expression, scope)) {
      case Evaluated(Object value) -> asData(value);
      case NotEvaluated(String problem) -> Computed.failed(problem);
    };
  }

  /**
   * Os itens calculados para um campo de lista: textos e números finitos,
   * sem lista dentro de lista (ADR 0041).
   */
  static Computed items(ExpressionEngine engine, String expression,
      Scope scope) {
    return switch (engine.evaluate(expression, scope)) {
      case Evaluated(Object value) -> asItems(value);
      case NotEvaluated(String problem) -> Computed.failed(problem);
    };
  }

  /**
   * O objeto ou a lista de um campo que pede um. O conteúdo é conferido por
   * quem chama, contra a estrutura do campo ({@link PayloadValues}).
   *
   * <p>
   * WHY: separado do dado simples, porque a condição de aceitar ali um objeto
   * mudaria o resultado de expressões que já rodam.
   */
  private static Computed structured(ExpressionEngine engine,
      String expression, Scope scope) {
    return switch (engine.evaluate(expression, scope)) {
      case Evaluated(Object value) ->
        value instanceof Map<?, ?> || value instanceof List<?>
            ? Computed.of(value)
            : Computed.failed(NOT_STRUCTURED);
      case NotEvaluated(String problem) -> Computed.failed(problem);
    };
  }

  /** O valor que o campo pede: o dado simples ou o objeto ou a lista. */
  static Computed ofField(ExpressionEngine engine, ItemField field,
      String expression, Scope scope) {
    return field instanceof ActivityField
        ? value(engine, expression, scope)
        : structured(engine, expression, scope);
  }

  private static Computed asItems(Object value) {
    if (!(value instanceof List<?> items)) {
      return Computed.failed(NOT_A_LIST);
    }
    List<Object> read = new ArrayList<>();
    for (Object item : items) {
      Computed one = asData(item);
      if (!one.ok() || one.value() instanceof Boolean) {
        return Computed.failed(NOT_A_LIST);
      }
      read.add(one.value());
    }
    return Computed.of(List.copyOf(read));
  }

  private static Computed asCondition(Object value) {
    if (value instanceof Boolean met) {
      return Computed.of(met);
    }
    return Computed.failed(NOT_A_CONDITION);
  }

  private static Computed asData(Object value) {
    if (value instanceof String || value instanceof Boolean) {
      return Computed.of(value);
    }
    if (value instanceof Number number
        && Double.isFinite(number.doubleValue())) {
      return Computed.of(number.doubleValue());
    }
    return Computed.failed(NOT_A_VALUE);
  }
}
