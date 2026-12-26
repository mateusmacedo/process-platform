package dev.processplatform.process.graph.domain.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Falso da linguagem de expressão para a execução: cada expressão tem o
 * resultado combinado no teste; a que não tem e é só um caminho
 * ({@code etapas.pedido.valor}, {@code entrada.valor},
 * {@code formulario.tipo}, {@code mensagem.numero}, {@code repeticao.item})
 * lê o dado do escopo.
 */
public final class ScriptedExpressions implements ExpressionEngine {

  private static final Pattern PATH = Pattern
      .compile("^(etapas\\.[a-z0-9_]+|entrada|formulario|mensagem|repeticao"
          + "|execucao)\\.[A-Za-z0-9_]+$");

  private final Map<String, Function<Scope, Evaluation>> rules = new HashMap<>();

  public ScriptedExpressions returning(String expression, Object value) {
    rules.put(expression, scope -> new Evaluated(value));
    return this;
  }

  public ScriptedExpressions failing(String expression, String message) {
    rules.put(expression, scope -> new NotEvaluated(message));
    return this;
  }

  public ScriptedExpressions computing(String expression,
      Function<Scope, Evaluation> rule) {
    rules.put(expression, rule);
    return this;
  }

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    Function<Scope, Evaluation> rule = rules.get(expression);
    if (rule != null) {
      return rule.apply(scope);
    }
    if (PATH.matcher(expression).matches()) {
      return read(expression, scope);
    }
    return new NotEvaluated("Expressão desconhecida: " + expression);
  }

  @Override
  public Check check(String expression) {
    return new Checked(List.of());
  }

  /** O valor do caminho no escopo, ou o dado ausente. */
  public static Evaluation read(String path, Scope scope) {
    String[] parts = path.split("\\.");
    Object value = switch (parts[0]) {
      case INPUT_ROOT -> scope.input().get(parts[1]);
      case FORM_ROOT -> scope.readsForm() ? scope.form().get(parts[1]) : null;
      case MESSAGE_ROOT -> scope.readsMessage()
          ? scope.message().get(parts[1])
          : null;
      case EXECUTION_ROOT -> scope.readsExecution()
          ? scope.execution().get(parts[1])
          : null;
      case REPETITION_ROOT -> scope.readsRepetition()
          ? scope.repetition().get(parts[1])
          : null;
      default -> stepValue(scope, parts[1], parts[2]);
    };
    if (value == null) {
      return new NotEvaluated("O dado " + path + " não existe.");
    }
    return new Evaluated(value);
  }

  private static Object stepValue(Scope scope, String step, String data) {
    Map<String, Object> values = scope.steps().get(step);
    return values == null ? null : values.get(data);
  }
}
