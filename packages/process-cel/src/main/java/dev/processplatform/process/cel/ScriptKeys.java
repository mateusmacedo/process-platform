package dev.processplatform.process.cel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelConstant;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelComprehension;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;

/**
 * As chaves do mapa que o script devolve, quando ele termina num mapa escrito,
 * direto ou depois de um ou mais {@code cel.bind}.
 *
 * <p>
 * NOTE: o {@code cel.bind} vira um laço sobre uma lista vazia que nunca dá uma
 * volta, com o resto do script como resultado.
 */
final class ScriptKeys {

  private ScriptKeys() {
  }

  static Optional<List<String>> of(CelAbstractSyntaxTree parsed) {
    CelExpr last = parsed.getExpr();
    while (last.getKind() == Kind.COMPREHENSION
        && isBinding(last.comprehension())) {
      last = last.comprehension().result();
    }
    return last.getKind() == Kind.MAP
        ? writtenKeys(last.map())
        : Optional.empty();
  }

  private static boolean isBinding(CelComprehension loop) {
    return isConstant(loop.loopCondition(), CelConstant.Kind.BOOLEAN_VALUE)
        && !loop.loopCondition().constant().booleanValue();
  }

  private static Optional<List<String>> writtenKeys(CelExpr.CelMap map) {
    List<String> keys = new ArrayList<>();
    for (CelExpr.CelMap.Entry entry : map.entries()) {
      if (!isConstant(entry.key(), CelConstant.Kind.STRING_VALUE)) {
        return Optional.empty();
      }
      keys.add(entry.key().constant().stringValue());
    }
    return Optional.of(List.copyOf(keys));
  }

  private static boolean isConstant(CelExpr expression,
      CelConstant.Kind kind) {
    return expression.getKind() == Kind.CONSTANT
        && expression.constant().getKind() == kind;
  }
}
