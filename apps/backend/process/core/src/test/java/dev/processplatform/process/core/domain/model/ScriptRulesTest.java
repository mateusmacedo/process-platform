package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.result;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.script;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.StepField;

/** O que a publicação recusa no bloco de script. */
class ScriptRulesTest {

  private static final StepField TOTAL = result("total",
      ActivityField.Type.NUMBER);
  private static final String READS_THE_ORDER = "{\"total\":"
      + " etapas.pedido.valor * 2.0}";

  private final DataRules rules = new DataRules(new FakeExpressions());

  private List<ValidationIssue> issuesOf(Node step) {
    Node order = node("p", NodeKind.TASK).with(NodeField.KEY, "pedido")
        .with(NodeField.FIELDS, List.of(
            StepField.of("f", "Valor", "number").withKey("valor")));
    return rules.of(graph(
        List.of(node("s", NodeKind.START), order, step, end("e")),
        List.of(link("s", "p"), link("p", step.id()),
            link(step.id(), "e"))),
        null);
  }

  private static List<String> messages(List<ValidationIssue> issues) {
    return issues.stream().map(ValidationIssue::message).toList();
  }

  @Test
  void acceptsTheScriptThatReturnsTheDeclaredResults() {
    assertEquals(List.of(),
        issuesOf(script("c", READS_THE_ORDER, TOTAL)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  ", "text/javascript"})
  void refusesTheFormatThatThePlatformDoesNotRun(String format) {
    List<ValidationIssue> issues = issuesOf(
        script("c", "fazer isto +", TOTAL).with(NodeField.SCRIPT_FORMAT,
            format));

    assertEquals(List.of("c: o formato do script precisa ser text/x-cel, o"
        + " único que a plataforma executa."), messages(issues));
    assertEquals("scriptFormat", issues.get(0).field());
  }

  @Test
  void asksForTheScriptAndForTheResults() {
    List<ValidationIssue> issues = issuesOf(script("c", " "));

    assertEquals(List.of("script-without-results:c", "missing-script:c"),
        keys(issues));
    assertEquals(List.of("fields", "script"),
        issues.stream().map(ValidationIssue::field).toList());
  }

  @Test
  void refusesTheResultThatAScriptDoesNotReturn() {
    List<ValidationIssue> issues = issuesOf(
        script("c", "etapas.pedido.valor", RunGraphs.list("itens", "text")));

    assertEquals(List.of("script-result-type:itens:c"), keys(issues));
  }

  @Test
  void pointsTheWritingErrorAndTheUnknownData() {
    assertEquals(
        List.of("c: o script: A expressão tem um erro de escrita perto da"
            + " posição 3."),
        messages(issuesOf(script("c", "1 +", TOTAL))));
    assertEquals(
        List.of("c: o script: o bloco p não tem o dado \"frete\"."),
        messages(issuesOf(
            script("c", "{\"total\": etapas.pedido.frete}", TOTAL))));
  }

  @Test
  void comparesTheWrittenKeysWithTheDeclaredResults() {
    List<ValidationIssue> issues = issuesOf(
        script("c", "{\"soma\": 1.0}", TOTAL,
            result("frete", ActivityField.Type.NUMBER)));

    assertEquals(
        List.of("c: o script não devolve \"total\", \"frete\", que o bloco"
            + " declara nos resultados.",
            "c: o script devolve \"soma\", que não está nos resultados"
                + " declarados."),
        messages(issues));
  }

  @Test
  void theKeysThatOnlyTheRunKnowsAreNotCompared() {
    assertEquals(List.of(),
        issuesOf(script("c", "etapas.pedido.valor", TOTAL)));
  }

  @Test
  void theFollowingStepsReadTheResults() {
    Node start = node("s", NodeKind.START);
    Node calc = script("c", "{\"total\": 1.0}", TOTAL).with(NodeField.KEY,
        "conta");
    Node next = script("d", "{\"total\": etapas.conta.total}", TOTAL);
    Node wrong = script("w", "{\"total\": etapas.conta.soma}", TOTAL);

    assertEquals(List.of("invalid-script:w"),
        keys(rules.of(graph(List.of(start, calc, next, wrong, end("e")),
            List.of(link("s", "c"), link("c", "d"), link("d", "w"),
                link("w", "e"))),
            null)));
  }
}
