package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RepetitionScope;
import dev.processplatform.process.graph.domain.model.StepField;

/** O que a expressão de um campo lê da repetição do bloco dela. */
class RepetitionDataTest {

  private final DataRules rules = new DataRules(new FakeExpressions());

  @Test
  void theInitialValueOfAForEachReadsEveryDataOfTheRepetition() {
    List<String> reads = RepetitionScope.ATTRIBUTES.stream()
        .map(attribute -> "repeticao." + attribute).toList();

    assertEquals(List.of(), forEachIssues(reads));
  }

  @Test
  void refusesTheRepetitionOutsideABlockThatRepeats() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f", "Nome", "text")
            .withInitial("repeticao.item")));

    List<ValidationIssue> issues = rules.of(around(human), null);

    assertEquals(List.of("field-initial:h:f"), keys(issues));
    assertEquals("h: o valor inicial do campo Nome: \"repeticao\" só existe"
        + " dentro de um bloco que repete.", issues.get(0).message());
    assertEquals("fields", issues.get(0).field());
  }

  @Test
  void refusesTheGroupAloneAndTheDataItDoesNotHave() {
    List<ValidationIssue> issues = forEachIssues(
        List.of("repeticao", "repeticao.indice"));

    assertEquals(List.of("field-initial:fe:f0", "field-initial:fe:f1"),
        keys(issues));
    assertEquals("fe: o valor inicial do campo Campo 1: leia um dado da"
        + " repetição como repeticao.<dado>.", issues.get(0).message());
    assertEquals("fe: o valor inicial do campo Campo 2: a repetição não tem"
        + " o dado \"indice\"; use item, numero, total, criadas, ativas, concluidas.",
        issues.get(1).message());
  }

  private List<ValidationIssue> forEachIssues(List<String> initials) {
    Node order = node("pedido", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f", "Itens", StepField.LIST)
            .withItemType("text").withKey("itens")));
    List<StepField> fields = initials.stream()
        .map(initial -> StepField.of("f" + initials.indexOf(initial), "",
            "text").withInitial(initial))
        .toList();
    Node each = node("fe", NodeKind.FOR_EACH)
        .with(NodeField.MAX_CONCURRENCY, 2.0)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.FIELDS, fields);
    return rules.of(
        graph(List.of(node("s", NodeKind.START), order, each, end("e")),
            List.of(link("s", "pedido"), link("pedido", "fe"),
                link("fe", "e"))),
        null);
  }
}
