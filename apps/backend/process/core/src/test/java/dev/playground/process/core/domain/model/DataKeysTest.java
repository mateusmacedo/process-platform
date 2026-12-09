package dev.playground.process.core.domain.model;

import static dev.playground.process.core.domain.model.TestGraphs.graph;
import static dev.playground.process.core.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DataKeysTest {

  @ParameterizedTest
  @ValueSource(strings = {"valor", "a1_b", "x"})
  void acceptsALowercaseKeyStartingWithALetter(String key) {
    assertTrue(DataKeys.isDataKey(key));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Valor", "1x", "_a", "a-b", "", "true", "in"})
  void refusesAKeyOutOfTheFormatOrReserved(String key) {
    assertFalse(DataKeys.isDataKey(key));
  }

  @Test
  void refusesAMissingOrTooLongKey() {
    assertFalse(DataKeys.isDataKey(null));
    assertFalse(DataKeys.isDataKey("a".repeat(41)));
    assertTrue(DataKeys.isDataKey("a".repeat(40)));
  }

  @ParameterizedTest
  @CsvSource({"Valor do pedido,valor_do_pedido", "Ação!,acao",
      "2ª via,dado_2_via", "!!!,dado", "'',dado", "for,dado"})
  void suggestsAKeyFromAName(String name, String key) {
    assertEquals(key, DataKeys.suggest(name));
  }

  @Test
  void cutsALongSuggestionWithoutATrailingSeparator() {
    String name = "a".repeat(39) + " b";

    assertEquals("a".repeat(39), DataKeys.suggest(name));
  }

  @Test
  void numbersAKeyAlreadyTaken() {
    assertEquals("valor", DataKeys.unique("valor", Set.of()));
    assertEquals("valor_2", DataKeys.unique("valor", Set.of("valor")));
    assertEquals("valor_3",
        DataKeys.unique("valor", Set.of("valor", "valor_2")));
    String longKey = "a".repeat(40);
    assertEquals("a".repeat(38) + "_2",
        DataKeys.unique(longKey, Set.of(longKey)));
  }

  @Test
  void keysTheNodesByTheWrittenOrSuggestedKey() {
    Graph graph = graph(List.of(
        node("a", NodeKind.TASK).with(NodeField.KEY, " pedido "),
        Node.of("b", NodeKind.TASK, "Pedido"),
        Node.of("c", NodeKind.TASK, "Revisar").with(NodeField.KEY, "Ruim"),
        node("t", NodeKind.TIMER)), List.of());

    List<OfferedStep> steps = OfferedStep.of(graph);

    assertEquals(List.of("pedido", "pedido_2", "revisar"),
        steps.stream().map(OfferedStep::key).toList());
  }

  @Test
  void offersTheDataEachKindProduces() {
    Node approval = node("ap", NodeKind.APPROVAL).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "Saída", "text"),
            StepField.of("f2", "Valor", "number").withKey("valor")));
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.DATA_OUTPUTS,
        List.of(new DataMapping("o1", "total", "1.0"),
            new DataMapping("o2", "total", "2.0"),
            new DataMapping("o3", "Ruim", "3.0")));
    Node wait = node("w", NodeKind.WAIT_EVENT);

    List<OfferedStep> steps = OfferedStep.of(graph(List.of(approval, sub,
        wait), List.of()));

    assertEquals(List.of("saida_2", "valor", "saida", "parecer"),
        steps.get(0).data());
    assertEquals(List.of("total"), steps.get(1).data());
    assertEquals(List.of("saida"), steps.get(2).data());
    assertTrue(steps.get(0).offers("parecer"));
  }

  @Test
  void findsAStepByItsKeyInTheContext() {
    OfferedStep step = new OfferedStep("n", "pedido", "Pedido", List.of());
    DataContext context = new DataContext(List.of(step), null, null);

    assertEquals(step, context.step("pedido").get());
    assertTrue(context.step("outro").isEmpty());
  }
}
