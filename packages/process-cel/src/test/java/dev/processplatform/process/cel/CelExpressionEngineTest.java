package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Broken;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluation;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

class CelExpressionEngineTest {

  private static final Map<String, Object> ORDER = Map.of("valor", 1500.0,
      "quantidade", 3.0, "nome", "Notebook");
  private static final Scope SCOPE = new Scope(Map.of("pedido", ORDER),
      Map.of("limite", 1000.0));

  private final ExpressionEngine engine = new CelExpressionEngine();

  private Object valueOf(String expression) {
    return assertInstanceOf(Evaluated.class,
        engine.evaluate(expression, SCOPE)).value();
  }

  private String failureOf(String expression) {
    return assertInstanceOf(NotEvaluated.class,
        engine.evaluate(expression, SCOPE)).message();
  }

  private List<List<String>> referencesOf(String expression) {
    return assertInstanceOf(Checked.class, engine.check(expression))
        .references();
  }

  @Test
  void returnsWholeNumberFunctionResultsAsDecimals() {
    assertEquals(8.0, valueOf("size(etapas.pedido.nome)"));
    assertEquals(1500.0, valueOf("int(etapas.pedido.valor)"));
  }

  @Test
  void returnsTheNumbersInsideListsAsDecimals() {
    assertEquals(List.of(List.of(1.0, 8.0), List.of()),
        valueOf("[[int(1.5), size(etapas.pedido.nome)], []]"));
  }

  @Test
  void returnsAGroupOfDataAsIs() {
    assertEquals(ORDER, valueOf("etapas.pedido"));
  }

  @Test
  void returnsTheLanguageNullAsAValue() {
    assertInstanceOf(Evaluated.class, engine.evaluate("null", Scope.EMPTY));
  }

  @Test
  void seesNoDataInAnEmptyScope() {
    assertEquals("O dado \"pedido\" não existe ou ainda não foi preenchido.",
        assertInstanceOf(NotEvaluated.class,
            engine.evaluate("etapas.pedido.valor > 1", Scope.EMPTY))
            .message());
  }

  @Test
  void evaluatesTheListMacros() {
    assertEquals(true,
        valueOf("[1, 2, 3].exists(x, x > etapas.pedido.quantidade - 1)"));
    assertEquals(false, valueOf("[1, 2].all(x, x > 1)"));
  }

  static Stream<Arguments> unsupportedOperations() {
    return Stream.of(Arguments.of("etapas.pedido.valor > \"mil\"", ">"),
        Arguments.of("etapas.pedido.valor < \"a\"", "<"),
        Arguments.of("etapas.pedido.valor <= \"a\"", "<="),
        Arguments.of("etapas.pedido.valor >= \"a\"", ">="),
        Arguments.of("etapas.pedido.nome - 1", "-"),
        Arguments.of("etapas.pedido.nome * 2", "*"),
        Arguments.of("etapas.pedido.nome / 2", "/"),
        Arguments.of("10 % 3", "%"), Arguments.of("1 + \"a\"", "+"),
        Arguments.of("!etapas.pedido.valor", "!"),
        Arguments.of("-etapas.pedido.nome", "-"),
        Arguments.of("size(1)", "size"));
  }

  @ParameterizedTest(name = "{0} falha em {1}")
  @MethodSource("unsupportedOperations")
  void namesTheOperationThatDoesNotAcceptTheData(String expression,
      String operation) {
    assertEquals("A operação \"" + operation
        + "\" não aceita os tipos de dado informados.",
        failureOf(expression));
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"foo(1)", "foo", "foo.bar",
      "etapas.pedido.valor && true"})
  void givesTheGenericReasonWhenTheLibraryDoesNotSayWhy(String expression) {
    assertEquals(FailureMessages.NOT_COMPUTED, failureOf(expression));
  }

  @Test
  void pointsToThePositionOfAWritingErrorStartingAtOne() {
    assertEquals("A expressão tem um erro de escrita perto da posição 4.",
        failureOf("1 +"));
    assertEquals(new Broken(
        "A expressão tem um erro de escrita perto da posição 1.", 1),
        engine.check(")"));
  }

  @Test
  void checksOnlyTheWritingNotTheTypes() {
    assertEquals(List.of(), referencesOf("1 + \"a\""));
  }

  @Test
  void listsNoDataReadByTheIterationVariablesOfAListMacro() {
    assertEquals(List.of(List.of("etapas", "pedido", "valor")),
        referencesOf("[1, 2].exists(x, x > etapas.pedido.valor)"));
    assertEquals(List.of(List.of("etapas", "pedido", "valor")),
        referencesOf("[1, 2].filter(x, x > etapas.pedido.valor).size() > 0"));
  }

  @Test
  void listsTheGroupWhenTheDataIsReadByIndex() {
    assertEquals(List.of(List.of("etapas")),
        referencesOf("etapas[\"pedido\"].valor"));
  }

  @Test
  void listsTheDataInsideMapAndMessageLiterals() {
    assertEquals(
        List.of(List.of("entrada", "limite"), List.of("etapas", "a", "b")),
        referencesOf("{\"chave\": entrada.limite}[\"chave\"] > etapas.a.b"));
    assertEquals(List.of(List.of("etapas", "a", "b")),
        referencesOf("Pedido{valor: etapas.a.b}"));
  }

  @Test
  void answersTheSameFromManyThreads() {
    List<Evaluation> evaluations = IntStream.range(0, 200).parallel()
        .mapToObj(
            index -> engine.evaluate("etapas.pedido.valor * 2", SCOPE))
        .toList();

    assertEquals(200, evaluations.stream()
        .filter(new Evaluated(3000.0)::equals).count());
  }
}
