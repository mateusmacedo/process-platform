package dev.processplatform.process.core.application.service;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Falso da linguagem de expressão que diz, por expressão registrada, o que ela
 * compara com texto escrito. Os dados lidos são os caminhos comparados; a
 * expressão não registrada não lê nem compara nada. O único cálculo é o do
 * padrão de {@code matches}, com a opção e o padrão nas entradas; o padrão mal
 * escrito não se calcula.
 */
public final class ComparingExpressions implements ExpressionEngine {

  private static final int STEP_DEPTH = 3;
  private static final int FORM_DEPTH = 2;

  private final Map<String, List<Comparison>> comparisons = new HashMap<>();

  public ComparingExpressions comparing(String expression,
      Comparison... compared) {
    comparisons.put(expression, List.of(compared));
    return this;
  }

  @Override
  public Evaluation evaluate(String expression, Scope scope) {
    Object option = scope.input().get("opcao");
    Object pattern = scope.input().get("padrao");
    if (option == null || pattern == null) {
      return new NotEvaluated("O falso não calcula.");
    }
    try {
      return new Evaluated(
          Pattern.compile((String) pattern).matcher((String) option).find());
    } catch (PatternSyntaxException badlyWritten) {
      return new NotEvaluated("O padrão está mal escrito.");
    }
  }

  @Override
  public Check check(String expression) {
    List<Comparison> compared = comparisons.getOrDefault(expression.strip(),
        List.of());
    List<List<String>> references = compared.stream()
        .map(ComparingExpressions::readBy).distinct().toList();
    return new Checked(references, compared);
  }

  /** Como o motor, o subcampo lido por macro é um dado do grupo. */
  private static List<String> readBy(Comparison comparison) {
    List<String> path = Arrays.asList(comparison.path().split("\\."));
    int depth = STEPS_ROOT.equals(path.get(0)) ? STEP_DEPTH : FORM_DEPTH;
    return path.subList(0, Math.min(depth, path.size()));
  }
}
