package dev.processplatform.process.cel;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.cel.common.navigation.CelNavigableAst;
import dev.cel.common.navigation.CelNavigableExpr;

/**
 * O que a regra que mostra um campo pode usar da linguagem.
 *
 * <p>
 * WHY: o painel calcula a mesma regra com outra biblioteca, e fora desta lista
 * as duas divergem: {@code string(10)} e {@code itens[0]}, por exemplo, dão
 * resultados diferentes. A lista é a mesma de {@code cel-form-rules.ts}, e os
 * casos comuns de {@code form-visibility-cases.json} provam cada item.
 */
final class FormRuleFunctions {

  private static final Set<String> ALLOWED = Set.of("_==_", "_!=_", "_<_",
      "_<=_", "_>_", "_>=_", "_&&_", "_||_", "!_", "_?_:_", "_+_", "_-_",
      "_*_", "_/_", "-_", "@in", "@not_strictly_false", "size", "contains",
      "startsWith", "endsWith", "matches");
  private static final Map<String, String> WRITTEN = Map.of("_[_]", "[ ]",
      "_%_", "%");

  private FormRuleFunctions() {
  }

  /** O primeiro nome que a regra não aceita, como a pessoa o escreve. */
  static Optional<String> refusedIn(CelAbstractSyntaxTree parsed) {
    return CelNavigableAst.fromAst(parsed).getRoot().allNodes()
        .flatMap(node -> nameUsedBy(node).stream())
        .filter(name -> !ALLOWED.contains(name))
        .map(name -> WRITTEN.getOrDefault(name, name)).findFirst();
  }

  private static Optional<String> nameUsedBy(CelNavigableExpr node) {
    if (node.getKind() == Kind.CALL) {
      return Optional.of(node.expr().call().function());
    }
    if (node.getKind() == Kind.STRUCT) {
      return Optional.of(node.expr().struct().messageName());
    }
    return Optional.empty();
  }
}
