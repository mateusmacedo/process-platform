package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O valor de uma chave tirado da carga de uma mensagem ou dos dados do
 * processo: o de cada propriedade, pelo id dela, e os nomes das que não puderam
 * ser calculadas.
 *
 * <p>
 * WHY: só os nomes saem daqui. O motivo que a linguagem de expressão dá para a
 * falha pode citar um dado lido, e o valor de uma chave não aparece em texto
 * nenhum.
 */
record RunKeyExtraction(Map<String, Object> values, List<String> failed) {

  static RunKeyExtraction of(RunCorrelationKey key,
      Map<String, Object> payload, ExpressionEngine engine) {
    Scope scope = Scope.ofMessage(readable(payload));
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> failed = new ArrayList<>();
    for (RunCorrelationKey.Part part : key.parts()) {
      Object value = valueOf(part.messagePath(), part.type(), scope, engine);
      if (value == null) {
        failed.add(part.name());
      } else {
        values.put(part.property(), value);
      }
    }
    return new RunKeyExtraction(values, failed);
  }

  /** {@code scope} são os dados das etapas do nível que declara a chave. */
  static RunKeyExtraction of(RunKeySubscription subscription, Scope scope,
      ExpressionEngine engine) {
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> failed = new ArrayList<>();
    for (RunKeySubscription.Source source : subscription.sources()) {
      Object value = valueOf(source.dataPath(), source.type(), scope, engine);
      if (value == null) {
        failed.add(source.name());
      } else {
        values.put(source.property(), value);
      }
    }
    return new RunKeyExtraction(values, failed);
  }

  /** O valor no tipo da propriedade, ou {@code null} sem um que sirva. */
  private static Object valueOf(String expression, RunKeyType type,
      Scope scope, ExpressionEngine engine) {
    return engine.evaluate(expression,
        scope) instanceof Evaluated(Object result) ? type.fit(result) : null;
  }

  /** A chave só vale com todas as propriedades preenchidas. */
  boolean complete() {
    return failed.isEmpty();
  }

  /** A carga como a expressão a lê: sem nulo e com cada número decimal. */
  private static Map<String, Object> readable(Map<String, Object> payload) {
    Map<String, Object> read = new LinkedHashMap<>();
    payload.forEach((name, value) -> {
      if (value != null) {
        read.put(name, readable(value));
      }
    });
    return read;
  }

  private static Object readable(Object value) {
    if (value instanceof Number number) {
      return number.doubleValue();
    }
    if (value instanceof List<?> items) {
      List<Object> read = new ArrayList<>();
      for (Object item : items) {
        if (item != null) {
          read.add(readable(item));
        }
      }
      return read;
    }
    if (value instanceof Map<?, ?> members) {
      Map<String, Object> read = new LinkedHashMap<>();
      members.forEach((name, item) -> {
        if (item != null) {
          read.put(String.valueOf(name), readable(item));
        }
      });
      return read;
    }
    return value;
  }
}
