package dev.processplatform.process.cel;

import java.util.Set;
import java.util.stream.Collectors;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.navigation.CelNavigableAst;
import dev.cel.runtime.CelEvaluationListener;

/**
 * Conta as voltas dos laços de uma avaliação, pela condição que cada volta
 * confere.
 *
 * <p>
 * WHY: a biblioteca para o laço que passa do teto com uma exceção, e o
 * {@code ||} e o {@code &&} em volta dele a absorvem. A contagem por fora
 * recusa a expressão inteira, como o painel faz com a mesma regra.
 *
 * <p>
 * NOTE: vale para uma avaliação só, que roda numa única thread.
 */
final class LoopCount implements CelEvaluationListener {

  private final Set<Long> conditions;
  private int loops;

  private LoopCount(Set<Long> conditions) {
    this.conditions = conditions;
  }

  static LoopCount of(CelAbstractSyntaxTree checked) {
    return new LoopCount(CelNavigableAst.fromAst(checked).getRoot().allNodes()
        .filter(node -> node.getKind() == Kind.COMPREHENSION)
        .map(node -> node.expr().comprehension().loopCondition().id())
        .collect(Collectors.toUnmodifiableSet()));
  }

  @Override
  public void callback(CelExpr expr, Object result) {
    if (conditions.contains(expr.id())) {
      loops++;
    }
  }

  boolean passed(int limit) {
    return loops > limit;
  }
}
