package dev.processplatform.process.cel;

import java.util.Collection;
import java.util.Optional;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.runtime.CelEvaluationListener;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Os tetos de um script enquanto ele roda: as voltas dos laços
 * ({@link LoopCount}) e o tamanho de cada valor no meio do cálculo.
 *
 * <p>
 * WHY: um texto somado a ele mesmo dobra a cada {@code cel.bind}, sem dar
 * nenhuma volta, e poucas linhas passam da memória do worker, que é de todas
 * as execuções. A biblioteca não limita o tamanho dos valores e absorve no
 * {@code ||} e no {@code &&} a falha de um lado: o teto que passou fica
 * guardado aqui e vale para o script inteiro.
 */
final class ScriptLimits implements CelEvaluationListener {

  /** Quantos caracteres ou itens um valor do script pode ter. */
  static final int MAX_VALUE_SIZE = 100_000;

  private final LoopCount loops;
  private boolean tooLarge;

  private ScriptLimits(LoopCount loops) {
    this.loops = loops;
  }

  static ScriptLimits of(CelAbstractSyntaxTree checked) {
    return new ScriptLimits(LoopCount.of(checked));
  }

  /** NOTE: a exceção só interrompe o cálculo; o motivo sai do teto guardado. */
  @Override
  public void callback(CelExpr expr, Object result) {
    loops.callback(expr, result);
    tooLarge = tooLarge || sizeOf(result) > MAX_VALUE_SIZE;
    if (tooLarge) {
      throw new IllegalStateException(FailureMessages.VALUE_TOO_LARGE);
    }
  }

  /** O teto que o script passou; vazio quando nenhum. */
  Optional<String> problem() {
    if (tooLarge) {
      return Optional.of(FailureMessages.VALUE_TOO_LARGE);
    }
    return loops.passed(ExpressionEngine.MAX_SCRIPT_ITERATIONS)
        ? Optional.of(FailureMessages.ITERATION_LIMIT)
        : Optional.empty();
  }

  private static int sizeOf(Object value) {
    if (value instanceof String text) {
      return text.length();
    }
    return value instanceof Collection<?> items ? items.size() : 0;
  }
}
