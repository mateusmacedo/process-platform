package dev.processplatform.process.cel;

import java.util.List;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.CelMutableAst;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.ast.CelMutableExpr;
import dev.cel.common.ast.CelMutableExpr.CelMutableCall;
import dev.cel.common.navigation.CelNavigableMutableAst;
import dev.cel.common.navigation.CelNavigableMutableExpr;

/**
 * Trata o tamanho que o {@code size} devolve como decimal: cada chamada vira
 * {@code double(size(...))}.
 *
 * <p>
 * WHY: o {@code size} devolve inteiro, e o CEL não compara inteiro com
 * decimal: {@code size(etapas.pedido.itens) > 2} falharia, porque o número
 * escrito já é decimal ({@link DecimalLiterals}). Assim cada número do
 * dialeto segue decimal (ADR 0019), e a expressão conta os itens de uma lista
 * (ADR 0041).
 */
final class DecimalSizes {

  private static final String SIZE = "size";
  private static final String DOUBLE = "double";

  private DecimalSizes() {
  }

  static CelAbstractSyntaxTree of(CelAbstractSyntaxTree parsed) {
    CelMutableAst mutable = CelMutableAst.fromCelAst(parsed);
    CelNavigableMutableExpr root = CelNavigableMutableAst.fromAst(mutable)
        .getRoot();
    List<CelMutableExpr> sizes = root.allNodes()
        .filter(DecimalSizes::isSize).map(CelNavigableMutableExpr::expr)
        .toList();
    long nextId = root.maxId() + 1;
    for (CelMutableExpr size : sizes) {
      asDecimal(size, nextId);
      nextId++;
    }
    return mutable.toParsedAst();
  }

  private static boolean isSize(CelNavigableMutableExpr node) {
    return node.getKind() == Kind.CALL
        && SIZE.equals(node.expr().call().function());
  }

  /**
   * NOTE: a chamada do {@code size} passa a um nó novo, com {@code id} que
   * nenhum outro nó usa, e o nó dela vira a conversão para decimal.
   */
  private static void asDecimal(CelMutableExpr size, long id) {
    CelMutableExpr counted = CelMutableExpr.ofCall(id, size.call());
    size.setCall(CelMutableCall.create(DOUBLE, counted));
  }
}
