package dev.processplatform.assistance.consumer.adapters.out.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.PartVerdict;
import dev.processplatform.assistance.core.domain.model.ProposalVerdict;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** Os ajustes do exemplo de referência, conferidos com a linguagem real. */
class AdjustmentScriptsTest {

  private static final ExpressionEngine DIALECT = new CelExpressionEngine();

  @Test
  void proposesTheConditionOfTheHighValue() {
    Map<?, ?> operation = proposedFor(SuggestionIntent.EDIT_BRANCH,
        new SuggestionSelection("n3", "b1", ""));

    assertEquals("setBranchComparison", operation.get("type"));
    assertEquals(List.of("n2", "valor", ">", "1000"), comparisonOf(operation));
  }

  @Test
  void proposesTheRuleOfTheJustification() {
    Map<?, ?> operation = proposedFor(SuggestionIntent.EDIT_FIELD,
        new SuggestionSelection("n2", "", "f3"));

    assertEquals("setFieldRule", operation.get("type"));
    assertEquals(true, operation.get("required"));
    assertEquals(List.of("", "urgente", "==", "true"),
        comparisonOf(operation));
  }

  private static List<Object> comparisonOf(Map<?, ?> operation) {
    return List.of(operation.get("dataNodeId"), operation.get("dataKey"),
        operation.get("operator"), operation.get("value"));
  }

  /** Cada parte passa como no laço, e depois o conjunto inteiro. */
  private static Map<?, ?> proposedFor(SuggestionIntent intent,
      SuggestionSelection selection) {
    Suggestion suggestion = requested(intent, selection);
    List<SuggestionPart> received = new ArrayList<>();
    for (ScriptedCall call : callsOf(intent)) {
      PartVerdict verdict = suggestion.examined(partOf(intent, call), received,
          DIALECT);
      assertNull(verdict.refusal(), call.name());
      received.add(verdict.part());
    }
    ProposalVerdict verdict = suggestion.reviewParts(received, DIALECT);
    assertNull(verdict.refusal());
    List<?> operations = (List<?>) verdict.proposal().toValues()
        .get("operations");
    assertEquals(1, operations.size());
    return (Map<?, ?>) operations.getFirst();
  }

  private static List<ScriptedCall> callsOf(SuggestionIntent intent) {
    return AdjustmentScripts.all().stream()
        .filter(script -> intent.value().equals(script.when().get("intent")))
        .flatMap(script -> script.turns().stream())
        .flatMap(turn -> turn.calls().stream()).toList();
  }

  private static SuggestionPart partOf(SuggestionIntent intent,
      ScriptedCall call) {
    return PartTool.offeredTo(intent).stream()
        .filter(tool -> tool.definition().name().equals(call.name()))
        .findFirst().orElseThrow().partOf(call.arguments());
  }

  private static Suggestion requested(SuggestionIntent intent,
      SuggestionSelection selection) {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
            new IdempotencyKey("key-ajuste")),
        Scenario.WORKSPACE, FakeGrants.ANA, "hash-1");
    return Suggestion.requested(origin,
        new SuggestionRequest(intent, "Ajuste do exemplo", List.of(),
            Scenario.base(), selection),
        design(), Scenario.LIMITS, Scenario.NOW);
  }

  private static Graph design() {
    List<StepField> fields = List.of(field("f1", "valor", "number"),
        field("f2", "urgente", "checkbox"),
        field("f3", "justificativa", "long-text"));
    List<Branch> branches = List.of(new Branch("b1", "Valor alto", null, null),
        new Branch("b2", "Demais", null, null));
    return Graph.of(
        List.of(Node.of("n1", NodeKind.START, "Início"),
            Node.of("n2", NodeKind.HUMAN_TASK, "Informar pedido")
                .with(NodeField.FIELDS, fields),
            Node.of("n3", NodeKind.DECISION, "Valor alto?")
                .with(NodeField.BRANCHES, branches)
                .with(NodeField.DEFAULT_BRANCH_ID, "b2")),
        List.of(Purchase.link("n1", "out", "n2"),
            Purchase.link("n2", "out", "n3")));
  }

  private static StepField field(String id, String key, String type) {
    return new StepField(id, key, type, false, null, key, null, null, null,
        null, null);
  }
}
