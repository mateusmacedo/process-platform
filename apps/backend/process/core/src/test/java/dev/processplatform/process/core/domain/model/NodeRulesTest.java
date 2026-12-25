package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.branches;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;

class NodeRulesTest {

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions());

  @Test
  void asksForAnIncomingConnection() {
    Graph graph = graph(List.of(node("s", NodeKind.START), end("e"),
        node("t", NodeKind.TASK)), List.of(link("s", "e"), link("t", "e")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals("t não tem conexão de entrada.",
        issue(issues, "no-input:t").message());
  }

  @Test
  void asksAGatheringNodeForTwoPaths() {
    Graph graph = around(node("m", NodeKind.MERGE));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals(List.of("few-inputs:m"), keys(issues));
    assertEquals("m precisa reunir pelo menos dois caminhos.",
        issues.get(0).message());
  }

  @Test
  void asksEachBranchToBeConnected() {
    Node decision = node("d", NodeKind.DECISION).with(NodeField.BRANCHES,
        branches("a", "b"));
    Graph graph = graph(List.of(node("s", NodeKind.START), decision,
        end("e")), List.of(link("s", "d"), link("d", "a", "e")));

    ValidationIssue unlinked = issue(validator.validate(graph),
        "branch-unlinked:d:b");

    assertEquals("d: o ramo \"Ramo b\" não está conectado.",
        unlinked.message());
    assertEquals("b", unlinked.itemId());
    assertEquals("branches", unlinked.field());
  }

  @Test
  void asksEachLabeledOutputToBeConnected() {
    Node approval = node("ap", NodeKind.APPROVAL).with(NodeField.ROLE, "Chefe");
    Graph graph = graph(List.of(node("s", NodeKind.START), approval,
        end("e")), List.of(link("s", "ap"), link("ap", "approved", "e")));

    ValidationIssue unlinked = issue(validator.validate(graph),
        "port-unlinked:rejected:ap");

    assertEquals("ap: a saída \"Rejeitado\" não está conectada.",
        unlinked.message());
    assertEquals("rejected", unlinked.itemId());
  }

  @Test
  void asksTheExpiredOutputOfADueInToBeConnected() {
    Duration dueIn = new Duration(8, "hours");
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ROLE, "R")
        .with(NodeField.DUE_IN, dueIn);
    Node approval = node("ap", NodeKind.APPROVAL).with(NodeField.ROLE, "R")
        .with(NodeField.DUE_IN, dueIn);
    Graph graph = graph(List.of(node("s", NodeKind.START), human, approval,
        end("e")),
        List.of(link("s", "h"), link("h", "ap"),
            link("ap", Ports.APPROVED, "e"), link("ap", Ports.REJECTED, "e")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals(List.of("port-unlinked:expired:h",
        "port-unlinked:expired:ap"), keys(issues));
    assertEquals("h: a saída \"Prazo expirado\" não está conectada.",
        issues.get(0).message());
    assertEquals(Severity.ERROR, issues.get(0).severity());
    assertEquals(Ports.EXPIRED, issues.get(1).itemId());
  }

  @Test
  void acceptsADueInWithTheExpiredOutputConnected() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ROLE, "R")
        .with(NodeField.DUE_IN, new Duration(2, "days"));
    Graph graph = graph(List.of(node("s", NodeKind.START), human, end("e")),
        List.of(link("s", "h"), link("h", "e"),
            link("h", Ports.EXPIRED, "e")));

    assertEquals(List.of(), validator.validate(graph));
  }

  @Test
  void asksTheSingleOutputToBeConnectedEvenOnAnException() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ROLE, "R");
    Node exception = node("x", NodeKind.EXCEPTION).attachedTo("h")
        .with(NodeField.EVENT_DEFINITIONS,
            List.of(EventDefinition.ErrorDefinition.of("d", null)));
    Graph base = around(human);
    Graph graph = graph(List.of(base.nodes().get(0), human, exception,
        base.nodes().get(2)), base.edges());

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals(List.of("no-output:x"), keys(issues));
    assertEquals("x não tem conexão de saída.", issues.get(0).message());
  }

  @Test
  void asksABranchingNodeForTwoBranches() {
    Node decision = node("d", NodeKind.DECISION).with(NodeField.BRANCHES,
        branches("a"));
    Graph graph = graph(List.of(node("s", NodeKind.START), decision,
        end("e")), List.of(link("s", "d"), link("d", "a", "e")));

    assertEquals(List.of("few-branches:d"), keys(validator.validate(graph)));
  }

  @Test
  void asksAnExceptionToBeAttachedToAnActivity() {
    Graph graph = graph(List.of(node("s", NodeKind.START),
        node("t", NodeKind.TASK), end("e"),
        node("x1", NodeKind.EXCEPTION),
        node("x2", NodeKind.EXCEPTION).attachedTo("s"),
        node("x3", NodeKind.EXCEPTION).attachedTo("ghost")),
        List.of(link("s", "t"), link("t", "e"), link("x1", "e"),
            link("x2", "e"), link("x3", "e")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals("x1 precisa estar preso a uma atividade: tarefa, aprovação, "
        + "envio, recebimento, subprocesso ou para cada.",
        issue(issues, "detached-exception:x1").message());
    assertTrue(keys(issues).contains("detached-exception:x2"));
    assertTrue(keys(issues).contains("detached-exception:x3"));
  }

  @ParameterizedTest
  @EnumSource(names = {"TASK", "HUMAN_TASK", "APPROVAL", "AUTOMATED_TASK",
      "SEND_MESSAGE", "RECEIVE_TASK", "SUBPROCESS", "FOR_EACH"})
  void acceptsAnExceptionOnEveryActivity(NodeKind kind) {
    Graph base = around(node("t", kind));
    Node exception = node("x", NodeKind.EXCEPTION).attachedTo("t");
    Graph graph = graph(List.of(base.nodes().get(0), base.nodes().get(1),
        exception, base.nodes().get(2)), base.edges());

    assertFalse(keys(validator.validate(graph))
        .contains("detached-exception:x"));
  }

  @ParameterizedTest
  @CsvSource({"HUMAN_TASK,role,não tem papel responsável",
      "APPROVAL,role,não tem papel aprovador",
      "AUTOMATED_TASK,system,não indica o sistema que executa a operação",
      "WAIT_EVENT,eventName,não indica o evento aguardado"})
  void warnsWhatIsMissingToOperateTheNode(NodeKind kind, String field,
      String text) {
    Node node = node("n", kind);
    Graph graph = kind == NodeKind.APPROVAL
        ? graph(List.of(node("s", NodeKind.START), node, end("e")),
            List.of(link("s", "n"), link("n", "approved", "e"),
                link("n", "rejected", "e")))
        : connectedByFirstOutput(node);

    ValidationIssue warning = issue(validator.validate(graph),
        "incomplete-" + field + ":n");

    assertEquals(Severity.WARNING, warning.severity());
    assertEquals("n " + text + ".", warning.message());
    assertEquals(field, warning.field());
  }

  @Test
  void warnsAMessageWithoutRecipientOrChannel() {
    Node message = node("m", NodeKind.SEND_MESSAGE).with(NodeField.RECIPIENT,
        " ");

    List<ValidationIssue> issues = validator.validate(around(message));

    assertEquals(List.of("incomplete-recipient:m", "incomplete-channel:m",
        "activity-missing:m", "connection-missing:m"), keys(issues));
  }

  @Test
  void warnsAnEndWithoutOutcome() {
    Graph graph = graph(List.of(node("s", NodeKind.START),
        node("e", NodeKind.END)), List.of(link("s", "e")));

    assertEquals(List.of("incomplete-outcome:e"),
        keys(validator.validate(graph)));
  }

  @Test
  void acceptsAFilledChannelAndOutcome() {
    Node message = node("m", NodeKind.SEND_MESSAGE)
        .with(NodeField.RECIPIENT, "Cliente")
        .with(NodeField.CHANNEL, "email");

    assertFalse(keys(validator.validate(around(message)))
        .contains("incomplete-channel:m"));
  }

  private static Graph connectedByFirstOutput(Node node) {
    String port = Ports.outputIdsOf(node).get(0);
    return graph(List.of(node("s", NodeKind.START), node, end("e")),
        List.of(link("s", node.id()), link(node.id(), port, "e")));
  }
}
