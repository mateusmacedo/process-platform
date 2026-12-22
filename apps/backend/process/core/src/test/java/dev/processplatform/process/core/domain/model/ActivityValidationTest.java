package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TestActivities;

/**
 * Os blocos que executam uma atividade do catálogo na semântica 3 (ADR 0044):
 * a atividade, a conexão diante do workspace, a entrada e o que deixa de ser
 * conferido.
 */
class ActivityValidationTest {

  private static final WorkspaceId WS = new WorkspaceId("w-1");
  private static final Instant NOW = Instant.parse("2026-12-13T12:00:00Z");
  private static final WorkspaceConnections ERP = workspaceWith("c-erp",
      ConnectionType.HTTP);

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions(), TestActivities.catalog());

  private static WorkspaceConnections workspaceWith(String id,
      ConnectionType type) {
    String destination = type == ConnectionType.HTTP
        ? "https://erp.example.com"
        : "avisos@example.com";
    ConnectionSettings settings = new ConnectionSettings("Conexão " + id,
        type, destination, ConnectionSettings.DEFAULT_CAPACITY, null, null, 60,
        RecipientDomains.none());
    return WorkspaceConnections.of(List.of(
        Connection.create(new ConnectionId(id), WS, settings, false, NOW)));
  }

  private List<ValidationIssue> validate(Graph graph,
      WorkspaceConnections connections) {
    return validator.validate(graph, PublishedGraphs.none(), connections);
  }

  private static Graph inSequence(Node first, Node second) {
    return graph(List.of(node("s", NodeKind.START), first, second, end("e")),
        List.of(link("s", first.id()), link(first.id(), second.id()),
            link(second.id(), "e")));
  }

  @Test
  void acceptsABlockWithTheActivityTheConnectionAndTheRequiredInputs() {
    assertEquals(List.of(), validate(around(request("a")), ERP));
  }

  @Test
  void asksABlockForTheActivityAndTheConnection() {
    List<ValidationIssue> issues = validate(
        around(node("a", NodeKind.AUTOMATED_TASK)), ERP);

    ValidationIssue activity = issue(issues, "activity-missing:a");
    assertTrue(activity.isError());
    assertEquals("activityType", activity.field());
    assertEquals("a: escolha a atividade que o bloco executa.",
        activity.message());
    ValidationIssue connection = issue(issues, "connection-missing:a");
    assertTrue(connection.isError());
    assertEquals("connectionId", connection.field());
  }

  @Test
  void refusesAnActivityOutsideTheCatalogAndARequestInASendMessage() {
    Node unknown = node("a", NodeKind.AUTOMATED_TASK)
        .with(NodeField.ACTIVITY_TYPE, "http.request.v9")
        .with(NodeField.CONNECTION_ID, "c-erp");
    Node message = block("m", NodeKind.SEND_MESSAGE, HTTP_REQUEST, "c-erp",
        "method", "\"GET\"", "path", "\"/\"");

    List<String> found = keys(validate(inSequence(unknown, message), ERP));

    assertTrue(found.contains("activity-unknown:a"), found::toString);
    assertTrue(found.contains("activity-not-message:m"), found::toString);
  }

  @Test
  void pointsTheRequiredInputWithoutExpressionByTheFieldName() {
    Node blank = block("a", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "  ");

    List<ValidationIssue> issues = validate(around(blank), ERP);

    ValidationIssue missing = issue(issues, "activity-input-missing:a:path");
    assertEquals("path", missing.itemId());
    assertEquals("inputMappings", missing.field());
    assertEquals(List.of("activity-input-missing:a:path"), keys(issues));
  }

  @Test
  void refusesAConnectionMissingFromTheWorkspaceOrOfAnotherType() {
    Graph graph = around(request("a"));

    assertEquals(List.of("connection-unknown:a"),
        keys(validate(graph, WorkspaceConnections.none())));
    assertEquals(List.of("connection-type-mismatch:a"),
        keys(validate(graph, workspaceWith("c-erp", ConnectionType.EMAIL))));
    assertEquals("connectionId", validate(graph, WorkspaceConnections.none())
        .get(0).field());
  }

  @Test
  void checksTheExpressionOfEachInputWithWhatTheStepSees() {
    Node reading = block("a", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "etapas.ninguem.id");

    List<ValidationIssue> issues = validate(around(reading), ERP);

    ValidationIssue expression = issue(issues,
        "activity-input-expression:a:path");
    assertTrue(expression.isError());
    assertEquals("path", expression.itemId());
    assertEquals("inputMappings", expression.field());
    assertEquals("a: o campo \"Caminho\" da entrada da atividade: não existe "
        + "bloco com a chave \"ninguem\".", expression.message());
  }

  @Test
  void readsTheActivityResultOfAnEarlierBlockByTheOutputNames() {
    Node next = block("b", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "etapas.a.body", "body",
        "etapas.a.campo_a");

    List<String> found = keys(validate(inSequence(request("a"), next), ERP));

    assertEquals(List.of("activity-input-expression:b:body"), found);
  }

  @Test
  void leavesOutTheDrawnFieldsAndTheOperationalWarningsOfAnActivityBlock() {
    Node drawn = withFields(request("a"),
        new StepField("f1", " ", "text", false, null, "Chave Ruim", null));

    assertEquals(List.of(), validate(around(drawn), ERP));
  }

  @Test
  void keepsTheOldRulesWhileTheBlockHasNoActivity() {
    Node drawn = withFields(node("a", NodeKind.AUTOMATED_TASK),
        new StepField("f1", " ", "text", false, null, null, null));

    List<String> found = keys(validate(around(drawn), ERP));

    assertTrue(found.contains("unnamed-field:f1:a"), found::toString);
    assertTrue(found.contains("incomplete-system:a"), found::toString);
    assertTrue(found.contains("activity-missing:a"), found::toString);
  }

  @Test
  void checksTheBlocksOfAnInnerCanvasInTheirOwnLevel() {
    Graph inner = around(request("a"));
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);

    List<ValidationIssue> root = validate(around(sub),
        WorkspaceConnections.none());
    List<ValidationIssue> level = validator.validateLevel(inner, sub,
        PublishedGraphs.none(), WorkspaceConnections.none());

    assertEquals(List.of("inner-issues:p"), keys(root));
    assertTrue(root.get(0).isError());
    assertEquals(List.of("connection-unknown:a"), keys(level));
    assertFalse(keys(validate(around(sub), ERP)).contains("inner-issues:p"));
  }
}
