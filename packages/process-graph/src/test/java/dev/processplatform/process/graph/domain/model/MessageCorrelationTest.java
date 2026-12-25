package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Match;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;

class MessageCorrelationTest {

  private static final Map<String, Object> PAYLOAD = Map.of("numero", 7,
      "loja", "centro");

  private static final RunCorrelationKey ORDER = key("Pedido", "numero");
  private static final RunCorrelationKey STORE = key("Loja", "loja");

  private static RunCorrelationKey key(String name, String field) {
    return new RunCorrelationKey("key-" + field, name,
        List.of(new RunCorrelationKey.Part("prop-" + field, "campo " + field,
            RunKeyType.ANY, "mensagem." + field)));
  }

  private static RunKeyCriterion filled(RunCorrelationKey key,
      Object value) {
    return new RunKeyCriterion(key, Binding.FILLED,
        Map.of(key.parts().getFirst().property(), value), List.of());
  }

  private static RunKeyCriterion open(RunCorrelationKey key) {
    return new RunKeyCriterion(key, Binding.OPEN, Map.of(), List.of());
  }

  private static RunKeyCriterion withoutValue(RunCorrelationKey key) {
    return new RunKeyCriterion(key, Binding.WITHOUT_VALUE, Map.of(),
        List.of(key.parts().getFirst().name()));
  }

  private static Match match(Map<String, Object> payload,
      RunKeyCriterion... criteria) {
    return MessageCorrelation.match(payload, List.of(criteria),
        new ScriptedExpressions());
  }

  private static Candidate<String> candidate(String name,
      RunKeyCriterion... criteria) {
    return new Candidate<>(name, List.of(criteria));
  }

  @SafeVarargs
  private static Choice<String> choose(Candidate<String>... candidates) {
    return MessageCorrelation.choose(PAYLOAD, List.of(candidates),
        new ScriptedExpressions());
  }

  @Test
  void aMessageWithoutKeysMatchesByItsName() {
    assertEquals(
        new Match(CorrelationResult.BY_NAME, List.of(), List.of()),
        match(PAYLOAD));
  }

  @Test
  void aFilledKeyMatchesOnlyTheSameValue() {
    assertEquals(
        new Match(CorrelationResult.MATCHED, List.of("Pedido"), List.of()),
        match(PAYLOAD, filled(ORDER, 7.0)));
    assertEquals(
        new Match(CorrelationResult.UNMATCHED, List.of("Pedido"), List.of()),
        match(PAYLOAD, filled(ORDER, 8.0)));
  }

  @Test
  void anOpenKeyTakesAnyValueUnlessAnotherOneDecides() {
    assertEquals(
        new Match(CorrelationResult.WILDCARD, List.of("Pedido"), List.of()),
        match(PAYLOAD, open(ORDER)));
    assertEquals(CorrelationResult.MATCHED,
        match(PAYLOAD, open(ORDER), filled(STORE, "centro")).result());
    assertEquals(CorrelationResult.UNMATCHED,
        match(PAYLOAD, open(ORDER), filled(STORE, "norte")).result());
  }

  @Test
  void oneEqualKeyAndOneDifferentKeyDiverge() {
    assertEquals(
        new Match(CorrelationResult.MISMATCHED, List.of("Loja"), List.of()),
        match(PAYLOAD, filled(ORDER, 7.0), filled(STORE, "norte")));
  }

  @Test
  void aKeyWithoutValueIsNotAWildcard() {
    assertEquals(new Match(CorrelationResult.KEY_WITHOUT_VALUE,
        List.of("Pedido"), List.of("campo numero")),
        match(PAYLOAD, withoutValue(ORDER)));
    assertEquals(CorrelationResult.KEY_WITHOUT_VALUE,
        match(PAYLOAD, withoutValue(ORDER), open(STORE)).result());
    assertEquals(CorrelationResult.MATCHED,
        match(PAYLOAD, withoutValue(ORDER), filled(STORE, "centro"))
            .result());
  }

  @Test
  void aMessageWithoutADeclaredKeyNamesTheMissingProperties() {
    Map<String, Object> incomplete = new HashMap<>();
    incomplete.put("numero", null);

    assertEquals(
        new Match(CorrelationResult.KEY_NOT_EXTRACTED, List.of(),
            List.of("campo numero", "campo loja")),
        match(incomplete, open(ORDER), filled(STORE, "centro"),
            open(ORDER)));
    assertEquals(CorrelationResult.KEY_NOT_EXTRACTED,
        match(Map.of("loja", "centro"), open(ORDER),
            filled(STORE, "centro")).result());
  }

  @Test
  void theExpressionReadsEveryNumberAsADecimalAndNoNull() {
    Map<String, Object> row = new HashMap<>();
    row.put("quantidade", 2);
    row.put("nota", null);
    Map<String, Object> payload = Map.of("itens",
        Arrays.asList(1, null, row));
    RunCorrelationKey items = new RunCorrelationKey("k", "Itens",
        List.of(new RunCorrelationKey.Part("p", "itens", RunKeyType.ANY,
            "mensagem")));
    ScriptedExpressions expressions = new ScriptedExpressions().computing(
        "mensagem",
        scope -> new Evaluated(String.valueOf(scope.message())));

    RunKeyExtraction extracted = RunKeyExtraction.of(items, payload,
        expressions);

    assertEquals(Map.of("p", "{itens=[1.0, {quantidade=2.0}]}"),
        extracted.values());
  }

  @Test
  void theOnlyEqualKeyWinsOverTheLooseWaits() {
    Choice<String> choice = choose(candidate("livre", open(ORDER)),
        candidate("nome"), candidate("igual", filled(ORDER, 7.0)),
        candidate("outra", filled(ORDER, 8.0)));

    assertEquals(new Choice<>(CorrelationResult.MATCHED, List.of("igual"),
        List.of("Pedido"), List.of()), choice);
    assertEquals(Optional.of("igual"), choice.chosen());
  }

  @Test
  void twoEqualKeysAreAmbiguous() {
    Choice<String> choice = choose(candidate("a", filled(ORDER, 7.0)),
        candidate("b", filled(ORDER, 7.0)));

    assertEquals(new Choice<>(CorrelationResult.AMBIGUOUS, List.of("a", "b"),
        List.of("Pedido"), List.of()), choice);
    assertEquals(Optional.empty(), choice.chosen());
  }

  @Test
  void aSingleLooseWaitReceivesTheMessage() {
    assertEquals(new Choice<>(CorrelationResult.WILDCARD, List.of("livre"),
        List.of("Pedido"), List.of()),
        choose(candidate("livre", open(ORDER)),
            candidate("outra", filled(ORDER, 8.0))));
    assertEquals(Optional.of("nome"), choose(candidate("nome")).chosen());
  }

  @Test
  void moreThanOneLooseWaitIsAmbiguous() {
    assertEquals(new Choice<>(CorrelationResult.AMBIGUOUS,
        List.of("livre", "nome"), List.of("Pedido"), List.of()),
        choose(candidate("livre", open(ORDER)), candidate("nome")));
  }

  @Test
  void aWaitThatMayOwnTheMessageKeepsItFromTheOthers() {
    RunCorrelationKey absent = key("Entrega", "entrega");

    assertEquals(new Choice<>(CorrelationResult.KEY_NOT_EXTRACTED,
        List.of("sem"), List.of(), List.of("campo entrega")),
        choose(candidate("nome"), candidate("sem", open(absent))));
    assertEquals(new Choice<>(CorrelationResult.MISMATCHED,
        List.of("diverge"), List.of("Loja"), List.of()),
        choose(candidate("nome"), candidate("diverge", filled(ORDER, 7.0),
            filled(STORE, "norte"))));
  }

  @Test
  void nobodyReceivesTheMessageOfAnotherRun() {
    assertEquals(new Choice<>(CorrelationResult.UNMATCHED, List.of(),
        List.of(), List.of()), choose(candidate("a", filled(ORDER, 8.0))));
    assertEquals(CorrelationResult.UNMATCHED, choose().result());
    assertEquals(new Choice<>(CorrelationResult.KEY_WITHOUT_VALUE,
        List.of("b"), List.of("Pedido"), List.of("campo numero")),
        choose(candidate("a", filled(ORDER, 8.0)),
            candidate("b", withoutValue(ORDER))));
  }

  @Test
  void everyResultHasAStableName() {
    assertEquals(
        List.of("matched", "wildcard", "by_name", "unmatched",
            "key_without_value", "correlation_mismatch", "key_not_extracted",
            "message_ambiguous"),
        Arrays.stream(CorrelationResult.values())
            .map(CorrelationResult::value).toList());
    assertTrue(CorrelationResult.BY_NAME.delivers());
    assertFalse(CorrelationResult.AMBIGUOUS.delivers());
  }

  @Test
  void aCriterionDistinguishesTheOpenKeyFromTheOneWithoutValue() {
    RunKeyValue ofAnotherShape = RunKeyValue.filled(RunKeyOwner.RUN,
        "key-numero", Map.of("prop-antiga", 7.0));
    RunKeyValue failed = RunKeyValue.withoutValue(RunKeyOwner.RUN,
        "key-numero", List.of("campo numero"));

    assertEquals(open(ORDER), RunKeyCriterion.of(ORDER, null));
    assertEquals(withoutValue(ORDER), RunKeyCriterion.of(ORDER, failed));
    assertEquals(withoutValue(ORDER),
        RunKeyCriterion.of(ORDER, ofAnotherShape));
    assertEquals(filled(ORDER, 7.0), RunKeyCriterion.of(ORDER, RunKeyValue
        .filled(RunKeyOwner.RUN, "key-numero", Map.of("prop-numero", 7.0))));
  }
}
