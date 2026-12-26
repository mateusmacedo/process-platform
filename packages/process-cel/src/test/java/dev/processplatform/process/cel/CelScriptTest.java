package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Broken;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

class CelScriptTest {

  private static final Scope SCOPE = new Scope(
      Map.of("pedido",
          Map.of("valor", 1500.0, "quantidade", 3.0, "nome", "Notebook",
              "itens", List.of("a", "b"))),
      Map.of("limite", 1000.0));
  private static final String TOTAL = """
      cel.bind(total, etapas.pedido.valor * etapas.pedido.quantidade,
        cel.bind(acima, total > entrada.limite, {
          "total": total,
          "alcada": acima ? "diretoria" : "gerencia",
          "revisar": acima,
          "itens": size(etapas.pedido.itens)
        }))
      """;

  private final ExpressionEngine engine = new CelExpressionEngine();

  private String failureOf(String script, Scope scope) {
    return assertInstanceOf(NotEvaluated.class,
        engine.evaluateScript(script, scope)).message();
  }

  @Test
  void returnsTheMapWithTheNamedValuesInTheMiddle() {
    assertEquals(
        new Evaluated(Map.of("total", 4500.0, "alcada", "diretoria",
            "revisar", true, "itens", 2.0)),
        engine.evaluateScript(TOTAL, SCOPE));
  }

  @Test
  void aBoundNameIsNotADataTheScriptReads() {
    assertEquals(
        new Checked(List.of(List.of("etapas", "pedido", "valor"),
            List.of("etapas", "pedido", "quantidade"),
            List.of("entrada", "limite"),
            List.of("etapas", "pedido", "itens"))),
        engine.checkScript(TOTAL));
  }

  @Test
  void tellsTheLineAndThePositionOfAWritingMistake() {
    Broken broken = assertInstanceOf(Broken.class,
        engine.checkScript("{\n  \"total\": 1 +\n}"));

    assertEquals("A expressão tem um erro de escrita perto da linha 3,"
        + " posição 1.", broken.message());
    assertEquals(broken.message(),
        failureOf("{\n  \"total\": 1 +\n}", SCOPE));
  }

  @Test
  void theOtherExpressionsDoNotNameValues() {
    assertInstanceOf(NotEvaluated.class,
        engine.evaluate("cel.bind(a, 1, a + 1)", SCOPE));
  }

  @Test
  void theScriptReadsOnlyTheStepsAndTheInputs() {
    assertEquals(FailureMessages.NOT_COMPUTED,
        failureOf("{\"a\": execucao.id}", SCOPE));
    assertEquals(FailureMessages.NOT_COMPUTED,
        failureOf("{\"a\": repeticao.item}", SCOPE));
  }

  @Test
  void tellsWhyTheScriptWasNotComputed() {
    assertEquals("O dado \"desconto\" não existe ou ainda não foi preenchido.",
        failureOf("{\"total\": etapas.pedido.desconto}", SCOPE));
  }

  /** O motivo vai para o log, e a chave é um valor da execução. */
  @Test
  void theReasonDoesNotShowAKeyBuiltWithTheData() {
    Scope named = new Scope(
        Map.of("pedido", Map.of("comprador", "Ana Souza")), Map.of());

    assertEquals(FailureMessages.NOT_COMPUTED, failureOf(
        "{\"alcada\": etapas.pedido[etapas.pedido.comprador]}", named));
  }

  @Test
  void theScriptHasItsOwnLengthLimitInEveryEngine() {
    String longest = "{\"a\": 1}" + " "
        .repeat(ExpressionEngine.MAX_SCRIPT_LENGTH - 8);

    for (ExpressionEngine each : List.of(engine, new CelExpressionEngine(5))) {
      assertEquals(new Evaluated(Map.of("a", 1.0)),
          each.evaluateScript(longest, SCOPE));
      assertEquals(
          new NotEvaluated("A expressão passa de 4000 caracteres."),
          each.evaluateScript(longest + " ", SCOPE));
      assertEquals(new Broken("A expressão passa de 4000 caracteres.", 0),
          each.checkScript(longest + " "));
    }
    assertEquals(Optional.empty(), engine.scriptKeysOf(longest + " "));
  }

  @Test
  void theScriptStopsAtItsIterationLimitInEveryEngine() {
    Scope most = numbers(ExpressionEngine.MAX_SCRIPT_ITERATIONS);
    Scope tooMany = numbers(ExpressionEngine.MAX_SCRIPT_ITERATIONS + 1);

    for (ExpressionEngine each : List.of(engine, new CelExpressionEngine(5),
        new CelExpressionEngine(1_000_000))) {
      assertEquals(new Evaluated(Map.of("a", true)), each.evaluateScript(
          "{\"a\": etapas.lista.numeros.all(n, n > 0)}", most));
      assertEquals(new NotEvaluated(FailureMessages.ITERATION_LIMIT),
          each.evaluateScript(
              "{\"a\": etapas.lista.numeros.all(n, n > 0) || true}",
              tooMany));
    }
  }

  /** O texto dobra a cada nome, sem nenhuma volta: 40 passariam de 1 TB. */
  @Test
  void aTextThatDoublesAtEveryNameStopsBeforeTheMemoryRunsOut() {
    StringBuilder script = new StringBuilder("cel.bind(v0, \"texto\", ");
    for (int step = 1; step <= 40; step++) {
      script.append("cel.bind(v%d, v%d + v%d, ".formatted(step, step - 1,
          step - 1));
    }
    script.append("{\"a\": v40}").append(")".repeat(41));

    assertTrue(script.length() < ExpressionEngine.MAX_SCRIPT_LENGTH);
    assertEquals(FailureMessages.VALUE_TOO_LARGE,
        failureOf(script.toString(), SCOPE));
  }

  @Test
  void aListThatDoublesStopsToo() {
    String script = "cel.bind(a, etapas.lista.numeros,"
        + " cel.bind(b, a + a, {\"a\": size(b + b)}))";

    assertEquals(FailureMessages.VALUE_TOO_LARGE,
        failureOf(script, numbers(ScriptLimits.MAX_VALUE_SIZE / 3)));
  }

  @Test
  void theTooLargeValueIsNotSavedByAnotherAnswer() {
    String script = "cel.bind(a, etapas.lista.numeros,"
        + " {\"a\": size(a + a) > 0 || true})";

    assertEquals(FailureMessages.VALUE_TOO_LARGE,
        failureOf(script, numbers(ScriptLimits.MAX_VALUE_SIZE)));
  }

  @Test
  void knowsTheKeysOfAWrittenMap() {
    assertEquals(Optional.of(List.of("a", "b")),
        engine.scriptKeysOf("{\"a\": 1, \"b\": 2}"));
    assertEquals(
        Optional.of(List.of("total", "alcada", "revisar", "itens")),
        engine.scriptKeysOf(TOTAL));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1 > 2 ? {\"a\": 1} : {\"b\": 1}",
      "{etapas.pedido.nome: 1}", "{1: 1}", "[1].map(n, {\"a\": n})", "{"})
  void doesNotGuessTheKeysThatOnlyTheCalculationTells(String script) {
    assertEquals(Optional.empty(), engine.scriptKeysOf(script));
  }

  private static Scope numbers(int size) {
    return new Scope(Map.of("lista",
        Map.of("numeros", Collections.nCopies(size, 1.0))), Map.of());
  }
}
