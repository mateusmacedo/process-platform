package dev.processplatform.assistance.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.Repetition;

class ReadToolsTest {

  private final Scenario scenario = new Scenario();
  private final Suggestion attempted = scenario.pending();
  private final AnswerLimits limits = AnswerFixtures.limits();

  @Test
  void readsTheDecisionWithItsBranches() {
    ToolResult result = new ReadStepDetail(limits).execute(attempted,
        Purchase.DECISION);

    String read = result.value().toString();
    assertFalse(result.refused());
    assertTrue(read.contains("Compra que pede a diretoria"), read);
    assertTrue(read.contains("etapas.pedido.valor > 1000"), read);
  }

  @Test
  void listsTheDataThatExistsBeforeTheBlock() {
    ToolResult result = new ListDataBefore(limits).execute(attempted,
        Purchase.DECISION);

    assertFalse(result.refused());
    assertTrue(result.value().toString().contains("valor"),
        result.value().toString());
  }

  @Test
  void listsNoDataOfAStepThatRepeats() {
    Graph whole = Purchase.graph();
    Graph repeating = Graph.of(whole.nodes().stream()
        .map(node -> node.id().equals(Purchase.REQUEST)
            ? node.with(NodeField.REPETITION, new Repetition("parallel", null,
                new Repetition.Source("count", "3"), null))
            : node)
        .toList(), whole.edges());
    Suggestion asked = Suggestion.requested(
        new Suggestion.Origin(attempted.id(), Scenario.WORKSPACE,
            FakeGrants.ANA, "hash-repeating"),
        Scenario.branchRequest("Acima de 5"), repeating, Scenario.LIMITS,
        Scenario.NOW);

    ToolResult result = new ListDataBefore(limits).execute(asked,
        Purchase.DECISION);

    assertFalse(result.refused());
    assertFalse(result.value().toString().contains("valor"),
        result.value().toString());
  }

  @Test
  void readsTheWholeFormOrTheFieldAskedFor() {
    ReadForm useCase = new ReadForm(limits);

    String form = useCase.execute(attempted, Purchase.REQUEST, "").value()
        .toString();
    String field = useCase
        .execute(attempted, Purchase.REQUEST, Purchase.URGENT).value()
        .toString();

    assertTrue(form.contains("Urgente"), form);
    assertTrue(form.contains("Justificativa"), form);
    assertTrue(field.contains("Urgente"), field);
    assertFalse(field.contains("Justificativa"), field);
  }

  @ParameterizedTest
  @CsvSource({"STEP, nada", "DATA, nada", "FORM, nada", "STEP, pagamento",
      "FIELD, pedido"})
  void refusesWhatIsNotInTheSharedSnapshot(String tool, String nodeId) {
    ToolResult result = read(tool, limits, nodeId);

    assertTrue(result.refused());
    assertEquals("unknown_reference", result.refusalCode(),
        result.value().toString());
  }

  @ParameterizedTest
  @CsvSource({"STEP, decisao", "DATA, decisao", "FORM, pedido"})
  void refusesAReadingThatIsTooLongInsteadOfCuttingIt(String tool,
      String nodeId) {
    ToolResult result = read(tool,
        AnswerFixtures.limits(AnswerFixtures.LOOP, 10, 60_000), nodeId);

    assertTrue(result.refused());
    assertTrue(result.value().keySet().stream().allMatch("code"::equals),
        result.value().toString());
  }

  private ToolResult read(String tool, AnswerLimits applied, String nodeId) {
    return switch (tool) {
      case "STEP" -> new ReadStepDetail(applied).execute(attempted, nodeId);
      case "DATA" -> new ListDataBefore(applied).execute(attempted, nodeId);
      case "FORM" -> new ReadForm(applied).execute(attempted, nodeId, "");
      default -> new ReadForm(applied).execute(attempted, nodeId, "outro");
    };
  }
}
