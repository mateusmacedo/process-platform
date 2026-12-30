package dev.processplatform.process.cel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.cel.common.CelAbstractSyntaxTree;
import dev.cel.common.ast.CelConstant;
import dev.cel.common.ast.CelExpr;
import dev.cel.common.ast.CelExpr.CelComprehension;
import dev.cel.common.ast.CelExpr.ExprKind.Kind;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Comparison;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Operator;

/**
 * Os caminhos dos dados que uma expressão lê, como {@code etapas.pedido.valor},
 * sem repetição e na ordem em que aparecem, e as comparações desses dados com
 * textos escritos na expressão.
 *
 * <p>
 * NOTE: uma sequência {@code a.b.c} conta como um caminho só, inclusive a que
 * o {@code has} confere. Acesso por índice, como {@code etapas["pedido"]}, só
 * deixa o grupo ({@code etapas}) como dado lido, e não entra em comparação. As
 * variáveis que um macro de lista cria ({@code exists}, {@code all},
 * {@code map}, {@code filter}) não são dados e ficam de fora dos caminhos; na
 * comparação, o subcampo delas vira o caminho da lista seguido do subcampo, e o
 * nome que o {@code cel.bind} dá a um dado vale o caminho dele.
 */
final class DataReferences {

  /** A constante e a expressão vazia não leem dado nenhum. */
  private static final Set<Kind> READS_NO_DATA = EnumSet.of(Kind.CONSTANT,
      Kind.NOT_SET);

  private static final Map<String, Operator> EQUALITIES = Map.of("_==_",
      Operator.EQUALS, "_!=_", Operator.NOT_EQUALS);

  private static final Map<String, Operator> TEXT_FUNCTIONS = Map.of(
      "startsWith", Operator.STARTS_WITH, "endsWith", Operator.ENDS_WITH,
      "contains", Operator.CONTAINS, "matches", Operator.MATCHES);

  private static final String MEMBERSHIP = "@in";
  private static final String CONDITIONAL = "_?_:_";
  private static final String CONCATENATION = "_+_";

  private final Set<List<String>> references = new LinkedHashSet<>();
  private final Set<Comparison> comparisons = new LinkedHashSet<>();

  private DataReferences() {
  }

  static Checked of(CelAbstractSyntaxTree parsed) {
    DataReferences reading = new DataReferences();
    reading.collect(parsed.getExpr(), Map.of());
    return new Checked(List.copyOf(reading.references),
        List.copyOf(reading.comparisons));
  }

  /**
   * NOTE: um tipo de expressão que uma versão nova da CEL venha a criar cai
   * no {@code default} e falha, em vez de esconder um dado que a expressão
   * lê.
   */
  private void collect(CelExpr expression, Map<String, Local> locals) {
    Kind kind = expression.getKind();
    if (READS_NO_DATA.contains(kind)) {
      return;
    }
    switch (kind) {
      case IDENT, SELECT -> collectSelection(expression, locals);
      case CALL -> collectCall(expression.call(), locals);
      case LIST -> collectAll(expression.list().elements(), locals);
      case MAP -> collectMap(expression.map(), locals);
      case STRUCT -> collectStruct(expression.struct(), locals);
      case COMPREHENSION -> collectLoop(expression.comprehension(), locals);
      default -> throw new IllegalStateException(
          "Tipo de expressão CEL sem tratamento: " + kind);
    }
  }

  private void collectSelection(CelExpr expression,
      Map<String, Local> locals) {
    Optional<List<String>> path = pathOf(expression);
    if (path.isEmpty()) {
      collect(expression.select().operand(), locals);
      return;
    }
    String root = path.get().get(0);
    if (!locals.containsKey(root)) {
      references.add(path.get());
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

  private void collectCall(CelExpr.CelCall call, Map<String, Local> locals) {
    compare(call, locals);
    call.target().ifPresent(target -> collect(target, locals));
    collectAll(call.args(), locals);
  }

  private void compare(CelExpr.CelCall call, Map<String, Local> locals) {
    String function = call.function();
    Operator equality = EQUALITIES.get(function);
    if (equality != null) {
      compareEitherSide(equality, call.args(), locals);
      return;
    }
    if (MEMBERSHIP.equals(function)) {
      compareWithList(call.args().get(0), call.args().get(1), locals);
      return;
    }
    Operator textFunction = TEXT_FUNCTIONS.get(function);
    if (textFunction != null) {
      compareByText(textFunction, call, locals);
    }
  }

  private void compareEitherSide(Operator operator, List<CelExpr> sides,
      Map<String, Local> locals) {
    compareWithText(operator, sides.get(0), sides.get(1), locals);
    compareWithText(operator, sides.get(1), sides.get(0), locals);
  }

  /** {@code matches} também se escreve como função, com o dado primeiro. */
  private void compareByText(Operator operator, CelExpr.CelCall call,
      Map<String, Local> locals) {
    List<CelExpr> operands = new ArrayList<>();
    call.target().ifPresent(operands::add);
    operands.addAll(call.args());
    if (operands.size() == 2) {
      compareWithText(operator, operands.get(0), operands.get(1), locals);
    }
  }

  private void compareWithText(Operator operator, CelExpr data, CelExpr text,
      Map<String, Local> locals) {
    Optional<String> literal = textOf(text);
    if (literal.isPresent()) {
      add(operator, data, List.of(literal.get()), locals);
    }
  }

  private void compareWithList(CelExpr data, CelExpr list,
      Map<String, Local> locals) {
    if (list.getKind() != Kind.LIST || !list.list().elements().stream()
        .allMatch(element -> element.getKind() == Kind.CONSTANT)) {
      return;
    }
    List<String> literals = list.list().elements().stream()
        .flatMap(element -> textOf(element).stream()).toList();
    if (!literals.isEmpty()) {
      add(Operator.IN, data, literals, locals);
    }
  }

  private void add(Operator operator, CelExpr data, List<String> literals,
      Map<String, Local> locals) {
    dataPathOf(data, locals).ifPresent(path -> comparisons
        .add(new Comparison(String.join(".", path), operator, literals)));
  }

  private static Optional<String> textOf(CelExpr expression) {
    if (expression.getKind() != Kind.CONSTANT || expression.constant()
        .getKind() != CelConstant.Kind.STRING_VALUE) {
      return Optional.empty();
    }
    return Optional.of(expression.constant().stringValue());
  }

  /** O dado que a expressão lê sem calcular nada sobre ele. */
  private static Optional<List<String>> dataPathOf(CelExpr expression,
      Map<String, Local> locals) {
    return pathOf(expression).flatMap(path -> {
      Local local = locals.get(path.get(0));
      return local == null ? Optional.of(path) : local.dataPathOf(path);
    });
  }

  private void collectMap(CelExpr.CelMap map, Map<String, Local> locals) {
    for (CelExpr.CelMap.Entry entry : map.entries()) {
      collect(entry.key(), locals);
      collect(entry.value(), locals);
    }
  }

  private void collectStruct(CelExpr.CelStruct struct,
      Map<String, Local> locals) {
    for (CelExpr.CelStruct.Entry entry : struct.entries()) {
      collect(entry.value(), locals);
    }
  }

  private void collectLoop(CelComprehension loop, Map<String, Local> locals) {
    collect(loop.iterRange(), locals);
    collect(loop.accuInit(), locals);
    Map<String, Local> inside = new HashMap<>(locals);
    inside.put(loop.iterVar(), elementOf(loop.iterRange(), locals));
    inside.put(loop.iterVar2(), Local.UNKNOWN);
    inside.put(loop.accuVar(), boundBy(loop, locals));
    collect(loop.loopCondition(), inside);
    collect(loop.loopStep(), inside);
    collect(loop.result(), inside);
  }

  /** O {@code filter} devolve itens da própria lista que ele percorre. */
  private static Local elementOf(CelExpr range, Map<String, Local> locals) {
    CelExpr source = range;
    while (source.getKind() == Kind.COMPREHENSION
        && keepsItems(source.comprehension())) {
      source = source.comprehension().iterRange();
    }
    return dataPathOf(source, locals).map(path -> new Local(path, true))
        .orElse(Local.UNKNOWN);
  }

  private static boolean keepsItems(CelComprehension loop) {
    CelExpr step = loop.loopStep();
    if (!isCall(step, CONDITIONAL)
        || !isCall(step.call().args().get(1), CONCATENATION)) {
      return false;
    }
    CelExpr added = step.call().args().get(1).call().args().get(1);
    return added.getKind() == Kind.LIST && added.list().elements().size() == 1
        && added.list().elements().get(0).getKind() == Kind.IDENT
        && added.list()
            .elements().get(0).ident().name().equals(loop.iterVar());
  }

  private static boolean isCall(CelExpr expression, String function) {
    return expression.getKind() == Kind.CALL
        && expression.call().function().equals(function);
  }

  /**
   * NOTE: o {@code cel.bind} é um laço que não percorre nada: a variável de
   * acumulação dele é o nome dado ao valor.
   */
  private static Local boundBy(CelComprehension loop,
      Map<String, Local> locals) {
    CelExpr condition = loop.loopCondition();
    boolean bindsAName = condition.getKind() == Kind.CONSTANT
        && condition.constant().getKind() == CelConstant.Kind.BOOLEAN_VALUE
        && !condition.constant().booleanValue();
    if (!bindsAName) {
      return Local.UNKNOWN;
    }
    return dataPathOf(loop.accuInit(), locals)
        .map(path -> new Local(path, false)).orElse(Local.UNKNOWN);
  }

  private void collectAll(List<CelExpr> expressions,
      Map<String, Local> locals) {
    for (CelExpr expression : expressions) {
      collect(expression, locals);
    }
  }

  /**
   * Uma variável criada pela expressão. {@code path} é o dado de onde ela vem,
   * vazio quando ela não vem de um dado; o item de uma lista
   * ({@code itemOfList}) só tem caminho próprio nos subcampos dele.
   */
  private record Local(List<String> path, boolean itemOfList) {

    private static final Local UNKNOWN = new Local(List.of(), false);

    Optional<List<String>> dataPathOf(List<String> written) {
      if (path.isEmpty() || (itemOfList && written.size() == 1)) {
        return Optional.empty();
      }
      List<String> full = new ArrayList<>(path);
      full.addAll(written.subList(1, written.size()));
      return Optional.of(full);
    }
  }
}
