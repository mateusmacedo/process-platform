package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TestActivities;

class FieldCheckRulesTest {

  private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");
  private static final FieldCheck CHECK = new FieldCheck("c-1",
      "/cnpj/{valor}", "CNPJ não encontrado.", FieldCheck.BLOCK);

  private static StepField text(String id, FieldCheck check) {
    return StepField.of(id, "Campo " + id, StepField.TEXT).withCheck(check);
  }

  private static Node with(NodeKind kind, StepField... fields) {
    return node("h", kind).with(NodeField.FIELDS, List.of(fields));
  }

  private static List<ValidationIssue> of(NodeKind kind, StepField... fields) {
    return StepFieldRules.of(with(kind, fields));
  }

  private static WorkspaceConnections workspace(ConnectionType type) {
    String destination = type == ConnectionType.HTTP
        ? "https://api.example.com"
        : "avisos@example.com";
    ConnectionSettings settings = new ConnectionSettings("Cadastro", type,
        destination, ConnectionSettings.DEFAULT_CAPACITY, null, null, 60,
        RecipientDomains.none());
    return WorkspaceConnections.of(List.of(Connection.create(
        new ConnectionId("c-1"), new WorkspaceId("w-1"), settings, false,
        NOW)));
  }

  private static List<ValidationIssue> connectionsOf(FieldCheck check,
      WorkspaceConnections connections) {
    return FieldCheckRules.connectionsOf(
        around(with(NodeKind.TASK, text("f", check))), connections);
  }

  @Test
  void acceptsACheckedTextInTheStepsThatAPersonResolves() {
    for (NodeKind kind : List.of(NodeKind.TASK, NodeKind.HUMAN_TASK,
        NodeKind.APPROVAL, NodeKind.FOR_EACH)) {
      assertEquals(List.of(), of(kind, text("f", CHECK)));
    }
    assertEquals(List.of(),
        connectionsOf(CHECK, workspace(ConnectionType.HTTP)));
  }

  @Test
  void refusesACheckOutOfAText() {
    StepField number = StepField.of("f", "Valor", "number").withCheck(CHECK);

    ValidationIssue found = issue(of(NodeKind.TASK, number),
        "field-check-type:f:h");

    assertEquals("h: o campo \"Valor\" só pode ser conferido por API se for "
        + "de texto.", found.message());
    assertEquals("fields", found.field());
  }

  @Test
  void refusesACheckInASubfield() {
    StepField group = StepField.of("g", "Sócios", StepField.GROUP)
        .withFields(List.of(text("f", CHECK)));

    assertEquals(List.of("field-check-in-group:f:h"),
        keys(of(NodeKind.TASK, group)));
  }

  @Test
  void refusesACheckInTheStepWithoutAPerson() {
    for (NodeKind kind : List.of(NodeKind.AUTOMATED_TASK,
        NodeKind.SEND_MESSAGE)) {
      assertEquals(List.of("field-check-without-person:f:h"),
          keys(of(kind, text("f", CHECK))));
    }
  }

  @Test
  void refusesAnInvalidPathMessageAndBehavior() {
    FieldCheck wrong = new FieldCheck("c-1", "https://x.example.com/{valor}",
        "m".repeat(FieldCheck.MAX_MESSAGE + 1), "retry");

    assertEquals(List.of("invalid-field-check-path:f:h",
        "invalid-field-check-message:f:h",
        "invalid-field-check-unavailable:f:h"),
        keys(of(NodeKind.TASK, text("f", wrong))));
  }

  @Test
  void refusesMoreThanFiveChecksInAStep() {
    List<StepField> fields = new ArrayList<>();
    for (int index = 1; index <= 5; index++) {
      fields.add(text("f" + index, CHECK));
    }
    Node five = node("h", NodeKind.TASK).with(NodeField.FIELDS,
        List.copyOf(fields));
    fields.add(text("f6", CHECK));
    Node six = node("h", NodeKind.TASK).with(NodeField.FIELDS, fields);

    assertEquals(List.of(), StepFieldRules.of(five));
    assertEquals("h passa de 5 campos conferidos por API.",
        StepFieldRules.of(six).get(0).message());
    assertEquals(1, StepFieldRules.of(six).size());
  }

  @Test
  void asksForAnHttpConnectionOfTheWorkspace() {
    FieldCheck none = new FieldCheck(" ", "/{valor}", "Recusado", null);

    assertEquals(List.of("field-check-without-connection:f:h"), keys(
        connectionsOf(none, workspace(ConnectionType.HTTP))));
    assertEquals(List.of("field-check-unknown-connection:f:h"),
        keys(connectionsOf(CHECK, WorkspaceConnections.none())));
    assertEquals(List.of("field-check-connection-type:f:h"),
        keys(connectionsOf(CHECK, workspace(ConnectionType.EMAIL))));
  }

  @Test
  void theConnectionOfACheckedFieldIsUsedAlsoInsideASubprocess() {
    Graph inner = around(with(NodeKind.TASK, text("f", CHECK)));
    Graph outer = around(node("p", NodeKind.SUBPROCESS)
        .with(NodeField.PROCESS, inner));

    assertEquals(Set.of(new ConnectionId("c-1")),
        FieldCheckRules.connectionIds(outer));
  }

  @Test
  void theIgnoredFieldsOfAnActivityBlockUseNoConnection() {
    Node activity = block("h", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-2")
        .with(NodeField.FIELDS, List.of(text("f", CHECK)));

    assertEquals(Set.of(), FieldCheckRules.connectionIds(around(activity)));
    assertEquals(List.of(), FieldCheckRules
        .connectionsOf(around(activity), WorkspaceConnections.none()));
  }

  @Test
  void theCheckEntersTheHashOnlyOfTheFormThatHasIt() {
    StepField plain = StepField.of("f", "F", StepField.TEXT);
    String without = CanonicalGraph.text(around(with(NodeKind.TASK, plain)));
    GraphHash one = GraphHash.of(around(with(NodeKind.TASK,
        plain.withCheck(CHECK))));
    GraphHash other = GraphHash.of(around(with(NodeKind.TASK, plain
        .withCheck(new FieldCheck("c-1", "/cnpj/{valor}",
            "CNPJ não encontrado.", FieldCheck.ALLOW)))));

    assertFalse(without.contains("check"));
    assertNotEquals(one, other);
    assertTrue(CanonicalGraph
        .text(around(with(NodeKind.TASK, plain.withCheck(CHECK))))
        .contains("\"check\""));
  }

  @Test
  void theValidationRefusesAnUnknownConnectionAlsoInASubprocess() {
    GraphValidator validator = new GraphValidator(new FakeExpressions(),
        TestActivities.catalog());
    Graph inner = around(with(NodeKind.TASK, text("f", CHECK)));
    Graph outer = around(node("p", NodeKind.SUBPROCESS)
        .with(NodeField.PROCESS, inner));

    assertTrue(keys(validator.validate(inner, PublishedGraphs.none(),
        WorkspaceConnections.none()))
        .contains("field-check-unknown-connection:f:h"));
    assertFalse(keys(validator.validate(inner, PublishedGraphs.none(),
        workspace(ConnectionType.HTTP)))
        .contains("field-check-unknown-connection:f:h"));
    assertTrue(keys(validator.validate(outer, PublishedGraphs.none(),
        WorkspaceConnections.none())).contains("inner-issues:p"));
    assertFalse(keys(validator.validate(outer, PublishedGraphs.none(),
        workspace(ConnectionType.HTTP))).contains("inner-issues:p"));
  }
}
