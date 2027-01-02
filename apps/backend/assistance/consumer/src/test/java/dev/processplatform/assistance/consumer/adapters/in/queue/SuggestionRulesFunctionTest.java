package dev.processplatform.assistance.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.ProposalJson;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.util.Set;

/** A regra e o prazo respondidos pelo consumidor, com o motor de verdade. */
@QuarkusTest
@TestProfile(QueueProfile.Suggestions.class)
class SuggestionRulesFunctionTest {

  private static final String MARK = "marca-do-texto-da-pessoa";
  private static final String TOO_LONG = "observação ".repeat(60).trim();
  private static final InferenceUsage USAGE = new InferenceUsage(
      "modelo-de-teste", 10, 5, 100);

  @Inject
  ConsumerWorld world;

  @Inject
  StubPermissions permissions;

  @Inject
  StubInference inference;

  @BeforeEach
  void startEmpty() {
    world.clear();
    permissions.clear();
    inference.clear();
    world.data().seed(AssistanceSettings.untouched(Scenario.WORKSPACE).change(
        true, InferenceProvider.ANTHROPIC, 0, FakeGrants.ANA,
        Instant.now().minus(Duration.ofDays(1))));
  }

  @Test
  void refusesARuleThatTheRealDialectDoesNotAccept() {
    Suggestion pending = seed(new SuggestionRequest(
        SuggestionIntent.EDIT_FIELD, MARK, List.of(), Scenario.base(),
        new SuggestionSelection(Purchase.REQUEST, "", Purchase.REASON)),
        withNoteBeforeTheReason());
    inference.answerNextWith(
        operation("set_field_rule", "setFieldRule", "nodeId",
            Purchase.REQUEST, "fieldId", Purchase.REASON, "dataKey", "nota",
            "operator", "==", "value", TOO_LONG),
        ended());
    inference.answerNextWith(ended());

    try (CapturedLines lines = CapturedLines.of("");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      deliver(pending);

      assertFalse(
          measures.containing("\"Reason\":\"out_of_dialect\"").isEmpty(),
          () -> measures.all().toString());
      assertEquals(List.of(), lines.containing(TOO_LONG));
      assertEquals(List.of(), measures.containing(TOO_LONG));
    }
    assertNotEquals(SuggestionStatus.READY, stored(pending).status());
  }

  @Test
  void countsTheDataThatMayNotExistInTheLineOfTheSuggestion() {
    Suggestion pending = seed(new SuggestionRequest(
        SuggestionIntent.EDIT_BRANCH, MARK, List.of(), Scenario.base(),
        new SuggestionSelection("final", "alto", "")), oneSided());
    inference.answerNextWith(
        compare("final", "alto", "extra", "nota"),
        explain(), ended());
    inference.answerNextWith(ended());

    try (CapturedLines lines = CapturedLines.of("")) {
      deliver(pending);

      String line = lines.containing("Suggestion answered").getFirst();
      assertTrue(line.contains("unguaranteedData=1"), line);
      assertFalse(line.contains("nota"), line);
    }
    assertEquals(SuggestionStatus.READY, stored(pending).status());
  }

  @Test
  void answersADeadlineWithItsIntentAndNothingOfWhatWasAsked() {
    Suggestion pending = seed(new SuggestionRequest(
        SuggestionIntent.EDIT_DEADLINE, MARK, List.of(), Scenario.base(),
        new SuggestionSelection(Purchase.REQUEST, "", "")), Purchase.graph());
    inference.answerNextWith(
        operation("set_deadline", "setDeadline", "nodeId", Purchase.REQUEST,
            "value", "2 days"),
        explain(), ended());
    inference.answerNextWith(ended());

    try (CapturedLines lines = CapturedLines.of("");
        CapturedLines measures = CapturedLines
            .of("dev.processplatform.metrics")) {
      deliver(pending);

      String line = lines.containing("Suggestion answered").getFirst();
      assertTrue(line.contains("intent=editDeadline"), line);
      for (String content : List.of(MARK, "2 days")) {
        assertEquals(List.of(), lines.containing(content));
        assertEquals(List.of(), measures.containing(content));
      }
    }
    assertEquals(SuggestionStatus.READY, stored(pending).status());
  }

  private Suggestion seed(SuggestionRequest request, Graph design) {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
            new IdempotencyKey("key-regra")),
        Scenario.WORKSPACE, FakeGrants.ANA, "hash-1");
    Suggestion pending = Suggestion.requested(origin, request, design,
        Scenario.LIMITS, Instant.now());
    world.seed(pending);
    return pending;
  }

  private void deliver(Suggestion pending) {
    String body = "{\"type\":\"assistance.suggestion-requested.v1\","
        + "\"workspaceId\":\"w-1\",\"suggestionId\":\""
        + pending.id().value() + "\"}";
    assertEquals(List.of(), SqsEvents.failuresOf(body));
  }

  private Suggestion stored(Suggestion pending) {
    return world.data().stored(Scenario.WORKSPACE, pending.id());
  }

  private static InferenceEvent ended() {
    return new InferenceEvent.TurnEnded(TurnStatus.COMPLETED, USAGE,
        Duration.ZERO);
  }

  private static InferenceEvent compare(String nodeId, String branchId,
      String dataNodeId, String dataKey) {
    return operation("set_branch_comparison", "setBranchComparison", "nodeId",
        nodeId, "branchId", branchId, "dataNodeId", dataNodeId, "dataKey",
        dataKey, "operator", ">", "value", "1000");
  }

  private static InferenceEvent operation(String tool, String type,
      Object... changed) {
    List<?> operations = (List<?>) new ProposalJson()
        .operation(type, changed).build().get("operations");
    Map<String, Object> arguments = new LinkedHashMap<>();
    ((Map<?, ?>) operations.getFirst())
        .forEach((name, value) -> arguments.put((String) name, value));
    arguments.keySet().retainAll(fieldsOf(tool));
    return call(tool, arguments);
  }

  private static Set<String> fieldsOf(String tool) {
    return PartTool.offeredTo(SuggestionIntent.DESCRIBE_PROCESS).stream()
        .map(PartTool::definition)
        .filter(definition -> definition.name().equals(tool))
        .findFirst()
        .orElseThrow()
        .input()
        .properties()
        .keySet();
  }

  private static InferenceEvent explain() {
    Map<?, ?> explanation = (Map<?, ?>) new ProposalJson().build()
        .get("explanation");
    Map<String, Object> arguments = new LinkedHashMap<>();
    explanation
        .forEach((name, value) -> arguments.put((String) name, value));
    return call("explain", arguments);
  }

  private static InferenceEvent call(String tool,
      Map<String, Object> arguments) {
    return new InferenceEvent.ToolRequested(
        new ToolCall("c-" + tool + arguments.hashCode(), tool, arguments));
  }

  private static Graph withNoteBeforeTheReason() {
    Graph graph = Purchase.graph();
    List<StepField> fields = List.of(
        new StepField("campo-nota", "Nota", "text", true, null, "nota", null,
            null, null, null, null),
        new StepField(Purchase.REASON, "Justificativa", "text", false, null,
            "justificativa", null, null, null, null, null));
    return Graph.of(graph.nodes().stream()
        .map(node -> node.id().equals(Purchase.REQUEST)
            ? node.with(NodeField.FIELDS, fields)
            : node)
        .toList(), graph.edges());
  }

  /** O dado {@code nota} nasce só num dos lados da primeira decisão. */
  private static Graph oneSided() {
    Node split = Node.of("lado", NodeKind.DECISION, "Precisa de nota?")
        .with(NodeField.BRANCHES, List.of(new Branch("sim", "Sim", null, null),
            new Branch("nao", "Não", null, null)));
    Node extra = Node.of("extra", NodeKind.HUMAN_TASK, "Extra")
        .with(NodeField.FIELDS, List.of(new StepField("campo-nota", "Nota",
            "number", true, null, "nota", null, null, null, null, null)));
    Node decision = Node.of("final", NodeKind.DECISION, "Alta?")
        .with(NodeField.BRANCHES,
            List.of(new Branch("alto", "Alta", null, null),
                new Branch("normal", "Normal", null, null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "normal");
    List<Edge> links = List.of(Purchase.link("lado", "sim", "extra"),
        Purchase.link("lado", "nao", "junta"),
        Purchase.link("extra", "out", "junta"),
        Purchase.link("junta", "out", "final"),
        Purchase.link("final", "alto", "fim"),
        Purchase.link("final", "normal", "fim"));
    return Graph.of(List.of(split, extra,
        Node.of("junta", NodeKind.MERGE, "Junta"), decision,
        Node.of("fim", NodeKind.END, "Fim")), links);
  }
}
