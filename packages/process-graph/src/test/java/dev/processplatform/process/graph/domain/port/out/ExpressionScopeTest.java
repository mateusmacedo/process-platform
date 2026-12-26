package dev.processplatform.process.graph.domain.port.out;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

class ExpressionScopeTest {

  @Test
  void theScopeOfStepsAndInputsHasNoForm() {
    Scope scope = new Scope(Map.of("pedido", Map.of("valor", 10.0)),
        Map.of("limite", 5.0));

    assertFalse(scope.readsForm());
    assertNull(scope.form());
    assertFalse(Scope.EMPTY.readsForm());
  }

  @Test
  void theScopeOfAFormHasOnlyTheAnswersEvenWithoutAny() {
    Map<String, Object> answers = new HashMap<>(Map.of("tipo", "PJ"));

    Scope scope = Scope.ofForm(answers);
    answers.clear();

    assertTrue(scope.readsForm());
    assertEquals(Map.of("tipo", "PJ"), scope.form());
    assertEquals(Map.of(), scope.steps());
    assertEquals(Map.of(), scope.input());
    assertTrue(Scope.ofForm(answers).readsForm());
  }

  @Test
  void aLanguageWithoutADialectForTheFormChecksTheRuleAsTheOthers() {
    ExpressionEngine engine = new ScriptedExpressions();
    String rule = "formulario.tipo";

    assertEquals(engine.check(rule), engine.checkFormRule(rule));
  }

  @Test
  void theRepetitionIsAddedToTheStepsAndTheInputs() {
    Scope outside = new Scope(Map.of("pedido", Map.of("valor", 10.0)),
        Map.of("limite", 5.0));

    Scope scope = outside.withRepetition(Map.of("numero", 3.0));

    assertTrue(scope.readsRepetition());
    assertEquals(Map.of("numero", 3.0), scope.repetition());
    assertEquals(outside.steps(), scope.steps());
    assertEquals(outside.input(), scope.input());
    assertFalse(outside.readsRepetition());
    assertNull(outside.repetition());
  }

  @Test
  void theScopeOfACandidateKeepsTheStepsAndAddsTheExecution() {
    Scope outside = new Scope(Map.of("pedido", Map.of("valor", 10.0)),
        Map.of());
    Scope scope = outside.withExecution(Map.of("iniciadaPor", "p-1"));

    assertTrue(scope.readsExecution());
    assertEquals(Map.of("iniciadaPor", "p-1"), scope.execution());
    assertEquals(outside.steps(), scope.steps());
    assertEquals(scope.execution(),
        scope.withRepetition(Map.of("item", "a")).execution());
    assertFalse(outside.readsExecution());
  }

  @Test
  void theScopeOfAMessageHasOnlyItsPayload() {
    Scope scope = Scope.ofMessage(Map.of("numero", 7.0));

    assertTrue(scope.readsMessage());
    assertEquals(Map.of("numero", 7.0), scope.message());
    assertFalse(scope.readsForm());
    assertEquals(Map.of(), scope.steps());
    assertTrue(Scope.ofMessage(Map.of()).readsMessage());
    assertFalse(Scope.EMPTY.readsMessage());
    assertNull(new Scope(Map.of(), Map.of(), Map.of()).message());
  }

  @Test
  void aLanguageWithoutADialectForTheMessageChecksThePathAsTheOthers() {
    ExpressionEngine engine = new ScriptedExpressions();
    String path = "mensagem.numero";

    assertEquals(engine.check(path), engine.checkMessagePath(path));
  }
}
