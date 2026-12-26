package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Arrays;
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
  void theFormRuleReadsTheAnswersAndNothingElse() {
    Scope form = Scope.ofForm(Map.of("tipo", "PJ", "valor", 1500.0));

    assertEquals(new Evaluated(true), engine.evaluate(
        "formulario.tipo == \"PJ\" && formulario.valor > 1000", form));
    assertInstanceOf(NotEvaluated.class,
        engine.evaluate("!has(etapas.pedido)", form));
    assertInstanceOf(NotEvaluated.class,
        engine.evaluate("!has(entrada.limite)", form));
  }

  @Test
  void theOtherExpressionsDoNotKnowTheForm() {
    assertEquals(FailureMessages.NOT_COMPUTED,
        failureOf("!has(formulario.tipo)"));
  }

  @Test
  void listsTheAnswersThatARuleReads() {
    assertEquals(
        List.of(List.of("formulario", "tipo"), List.of("formulario", "valor")),
        referencesOf("has(formulario.tipo) && formulario.valor > 10"));
  }

  @ParameterizedTest
  @MethodSource("whatARuleDoesNotAccept")
  void theFormRuleRefusesWhatThePanelComputesDifferently(String rule,
      String name) {
    String message = "A expressão usa \"" + name
        + "\", que a regra de exibição não aceita.";
    Scope form = Scope
        .ofForm(Map.of("valor", 10.0, "itens", List.of(1.0)));

    assertEquals(new Broken(message, 0), engine.checkFormRule(rule));
    assertEquals(new NotEvaluated(message), engine.evaluate(rule, form));
    assertInstanceOf(Checked.class, engine.check(rule));
  }

  static Stream<Arguments> whatARuleDoesNotAccept() {
    return Stream.of(
        Arguments.of("string(formulario.valor) == \"10\"", "string"),
        Arguments.of("double(\"5\") == 5", "double"),
        Arguments.of("formulario.itens[0] == 1", "[ ]"),
        Arguments.of("formulario.valor % 2 == 0", "%"),
        Arguments.of("formulario.itens.exists(i, int(i) == 1)", "int"),
        Arguments.of("google.protobuf.Duration{} == 1",
            "google.protobuf.Duration"));
  }

  @Test
  void checksTheWritingAndTheLengthOfAFormRule() {
    assertEquals(new Checked(List.of(List.of("formulario", "itens"))),
        engine.checkFormRule("formulario.itens.all(i, i > 0)"));
    assertInstanceOf(Broken.class, engine.checkFormRule("formulario.tipo =="));
    assertEquals(new Broken("A expressão passa de 500 caracteres.", 0),
        engine.checkFormRule(" ".repeat(501)));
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

  @Test
  void theMessagePathReadsThePayloadAndNothingElse() {
    Scope message = Scope.ofMessage(Map.of("numero", 7.0, "cliente", "Ana"));

    assertEquals(new Evaluated(7.0),
        engine.evaluate("mensagem.numero", message));
    assertEquals(new Evaluated("Ana-7"), engine.evaluate(
        "mensagem.cliente + \"-\" + string(int(mensagem.numero))", message));
    assertEquals(new Evaluated(Map.of("numero", 7.0, "cliente", "Ana")),
        engine.evaluate("mensagem", message));
    assertInstanceOf(NotEvaluated.class,
        engine.evaluate("has(etapas.pedido)", message));
    assertInstanceOf(NotEvaluated.class,
        engine.evaluate("mensagem.numero", SCOPE));
  }

  @Test
  void aFieldTheMessageDoesNotBringIsNotEvaluated() {
    assertEquals(
        new NotEvaluated(
            "O dado \"loja\" não existe ou ainda não foi preenchido."),
        engine.evaluate("mensagem.loja", Scope.ofMessage(Map.of())));
  }

  @Test
  void checksTheWritingAndTheReferencesOfAMessagePath() {
    assertEquals(new Checked(List.of(List.of("mensagem", "numero"))),
        engine.checkMessagePath("mensagem.numero"));
    assertInstanceOf(Broken.class, engine.checkMessagePath("mensagem."));
  }

  @Test
  void theLimitedEngineAlsoLimitsTheMessagePath() {
    ExpressionEngine limited = new CelExpressionEngine(5);
    Scope message = Scope.ofMessage(Map.of("numero", 7.0));

    assertEquals(new Evaluated(7.0),
        limited.evaluate("mensagem.numero", message));
    assertInstanceOf(NotEvaluated.class, limited
        .evaluate("[1, 2, 3, 4, 5, 6, 7].all(x, x > 0)", message));
  }

  @Test
  void theRepetitionReadsTheStepsTheInputsAndItsOwnData() {
    Scope third = SCOPE
        .withRepetition(Map.of("item", "Caixa", "numero", 3.0, "total", 12.0));

    assertEquals(new Evaluated("Caixa: 3 de 12"),
        engine.evaluate("repeticao.item + \": \" + string("
            + "int(repeticao.numero)) + \" de \" + string("
            + "int(repeticao.total))", third));
    assertEquals(new Evaluated(4500.0),
        engine.evaluate("etapas.pedido.valor * repeticao.numero", third));
    assertEquals(new Evaluated(true),
        engine.evaluate("entrada.limite > repeticao.numero", third));
  }

  @Test
  void theOtherExpressionsDoNotKnowTheRepetition() {
    assertEquals(FailureMessages.NOT_COMPUTED,
        failureOf("!has(repeticao.item)"));
  }

  @Test
  void listsTheRepetitionDataThatAnExpressionReads() {
    assertEquals(List.of(List.of("repeticao", "numero"),
        List.of("repeticao", "total")),
        referencesOf("repeticao.numero == repeticao.total"));
  }

  @Test
  void theCandidateReadsTheStepsTheInputsAndTheExecution() {
    Scope started = SCOPE.withExecution(Map.of("iniciadaPor", "p-1"));

    assertEquals(new Evaluated("p-1"),
        engine.evaluate("execucao.iniciadaPor", started));
    assertEquals(new Evaluated("Compras"), engine.evaluate(
        "etapas.pedido.valor > entrada.limite ? \"Compras\" : \"Loja\"",
        started));
    assertInstanceOf(NotEvaluated.class, engine
        .evaluate("execucao.iniciadaPor", SCOPE.withExecution(Map.of())));
    assertEquals(FailureMessages.NOT_COMPUTED,
        failureOf("!has(execucao.iniciadaPor)"));
  }

  @Test
  void theCandidateOfAnInstanceReadsTheRepetitionAndTheExecution() {
    Scope started = SCOPE.withExecution(Map.of("iniciadaPor", "p-1"));
    Scope second = started
        .withRepetition(Map.of("item", "ana@casa.com", "numero", 2.0));

    assertEquals(new Evaluated("ana@casa.com"),
        engine.evaluate("repeticao.item", second));
    assertEquals(new Evaluated("p-1"),
        engine.evaluate("execucao.iniciadaPor", second));
    assertInstanceOf(NotEvaluated.class,
        engine.evaluate("repeticao.item", started));
  }

  @Test
  void theLimitedEngineAlsoLimitsTheRepetition() {
    ExpressionEngine limited = new CelExpressionEngine(5);
    Scope first = Scope.EMPTY.withRepetition(Map.of("numero", 1.0));

    assertEquals(new Evaluated(1.0),
        limited.evaluate("repeticao.numero", first));
    assertInstanceOf(NotEvaluated.class, limited
        .evaluate("[1, 2, 3, 4, 5, 6, 7].all(x, x > 0)", first));
  }

  @Test
  void theListWithAnEmptyPositionIsReadPositionByPosition() {
    List<String> verdicts = Arrays.asList("Aprovado", null, "Aprovado");
    Scope answered = new Scope(
        Map.of("diretoria", Map.of("saida", verdicts)), Map.of());

    assertEquals(new Evaluated(true), engine.evaluate(
        "size(etapas.diretoria.saida.filter(s, s == \"Aprovado\")) >= 2",
        answered));
    assertEquals(new Evaluated(false), engine.evaluate(
        "etapas.diretoria.saida.exists(s, s == \"Rejeitado\")", answered));
    assertEquals(new Evaluated(verdicts),
        engine.evaluate("etapas.diretoria.saida", answered));
  }
}
