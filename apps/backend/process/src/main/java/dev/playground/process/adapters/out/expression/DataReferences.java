package dev.playground.process.adapters.out.expression;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelComprehension;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Os caminhos dos dados que uma expressão lê, como {@code etapas.pedido.valor},
 * sem repetição e na ordem em que aparecem.
 *
 * <p>
 * NOTE: uma sequência {@code a.b.c} conta como um caminho só, inclusive a que
 * o {@code has} confere. Acesso por índice, como {@code etapas["pedido"]}, só
 * deixa o grupo ({@code etapas}) como dado lido. As variáveis que um macro de
 * lista cria ({@code exists}, {@code all}, {@code map}, {@code filter}) não
 * são dados e ficam de fora.
 */
final class DataReferences {

  private DataReferences() {
  }

  static List<List<String>> of(CelAbstractSyntaxTree parsed) {
    Set<List<String>> found = new LinkedHashSet<>();
    collect(parsed.getExpr(), Set.of(), found);
    return List.copyOf(found);
  }

  /** A constante e a expressão vazia não leem dado nenhum. */
  private static final Set<Kind> READS_NO_DATA = EnumSet.of(Kind.CONSTANT,
      Kind.NOT_SET);

  /**
   * NOTE: um tipo de expressão que uma versão nova da CEL venha a criar cai
   * no {@code default} e falha, em vez de esconder um dado que a expressão
   * lê.
   */
  private static void collect(CelExpr expression, Set<String> locals,
      Set<List<String>> found) {
    Kind kind = expression.getKind();
    if (READS_NO_DATA.contains(kind)) {
      return;
    }
    switch (kind) {
      case IDENT, SELECT -> collectSelection(expression, locals, found);
      case CALL -> collectCall(expression.call(), locals, found);
      case LIST -> collectAll(expression.list().elements(), locals, found);
      case MAP -> collectMap(expression.map(), locals, found);
      case STRUCT -> collectStruct(expression.struct(), locals, found);
      case COMPREHENSION -> collectLoop(expression.comprehension(), locals,
          found);
      default -> throw new IllegalStateException(
          "Tipo de expressão CEL sem tratamento: " + kind);
    }
  }

  private static void collectSelection(CelExpr expression, Set<String> locals,
      Set<List<String>> found) {
    Optional<List<String>> path = pathOf(expression);
    if (path.isEmpty()) {
      collect(expression.select().operand(), locals, found);
      return;
    }
    String root = path.get().get(0);
    if (!locals.contains(root)) {
      found.add(path.get());
    }
  }

  private static Optional<List<String>> pathOf(CelExpr expression) {
    Deque<String> names = new ArrayDeque<>();
    CelExpr current = expression;
    while (current.getKind() == Kind.SELECT) {
      names.addFirst(current.select().field());
      current = current.select().operand();
    }
    if (current.getKind() != Kind.IDENT) {
      return Optional.empty();
    }
    names.addFirst(current.ident().name());
    return Optional.of(List.copyOf(names));
  }

  private static void collectCall(CelExpr.CelCall call, Set<String> locals,
      Set<List<String>> found) {
    call.target().ifPresent(target -> collect(target, locals, found));
    collectAll(call.args(), locals, found);
  }

  private static void collectMap(CelExpr.CelMap map, Set<String> locals,
      Set<List<String>> found) {
    for (CelExpr.CelMap.Entry entry : map.entries()) {
      collect(entry.key(), locals, found);
      collect(entry.value(), locals, found);
    }
  }

  private static void collectStruct(CelExpr.CelStruct struct,
      Set<String> locals, Set<List<String>> found) {
    for (CelExpr.CelStruct.Entry entry : struct.entries()) {
      collect(entry.value(), locals, found);
    }
  }

  private static void collectLoop(CelComprehension loop, Set<String> locals,
      Set<List<String>> found) {
    collect(loop.iterRange(), locals, found);
    collect(loop.accuInit(), locals, found);
    Set<String> inside = new HashSet<>(locals);
    inside.add(loop.iterVar());
    inside.add(loop.iterVar2());
    inside.add(loop.accuVar());
    collect(loop.loopCondition(), inside, found);
    collect(loop.loopStep(), inside, found);
    collect(loop.result(), inside, found);
  }

  private static void collectAll(List<CelExpr> expressions, Set<String> locals,
      Set<List<String>> found) {
    for (CelExpr expression : expressions) {
      collect(expression, locals, found);
    }
  }
}
