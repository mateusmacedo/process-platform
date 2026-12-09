package dev.playground.process.adapters.out.expression;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.CelMutableAst;
import dev.cel.common.ast.CelConstant;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.ast.CelMutableExpr;
import dev.cel.common.navigation.CelNavigableMutableAst;
import dev.cel.common.navigation.CelNavigableMutableExpr;

/**
 * Trata cada número inteiro escrito na expressão como decimal.
 *
 * <p>
 * WHY: os números dos campos são decimais, e o CEL não mistura inteiro com
 * decimal numa conta: {@code valor * 2} falharia, e a pessoa teria de escrever
 * {@code valor * 2.0}. É a regra do dialeto do ADR 0019, a mesma do adaptador
 * do painel.
 */
final class DecimalLiterals {

  private DecimalLiterals() {
  }

  static CelAbstractSyntaxTree of(CelAbstractSyntaxTree parsed) {
    CelMutableAst mutable = CelMutableAst.fromCelAst(parsed);
    CelNavigableMutableAst.fromAst(mutable).getRoot().allNodes()
        .forEach(DecimalLiterals::asDecimal);
    return mutable.toParsedAst();
  }

  private static void asDecimal(CelNavigableMutableExpr node) {
    if (node.getKind() != Kind.CONSTANT) {
      return;
    }
    CelMutableExpr expression = node.expr();
    CelConstant constant = expression.constant();
    if (constant.getKind() == CelConstant.Kind.INT64_VALUE) {
      expression
          .setConstant(CelConstant.ofValue((double) constant.int64Value()));
    } else if (constant.getKind() == CelConstant.Kind.UINT64_VALUE) {
      expression.setConstant(
          CelConstant.ofValue(constant.uint64Value().doubleValue()));
    }
  }
}
