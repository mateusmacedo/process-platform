package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;

class GraphValidatorTest {

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions());

  @Test
  void findsNothingInTheSmallestCompleteFlow() {
    Graph graph = around(node("t", NodeKind.TASK));

    assertEquals(List.of(), validator.validate(graph));
  }

  @Test
  void asksForAStart() {
    List<ValidationIssue> issues = validator.validate(
        graph(List.of(node("a", NodeKind.TASK)), List.of()));

    ValidationIssue missing = issue(issues, "missing-start");
    assertEquals("O processo não tem um bloco Início.", missing.message());
    assertNull(missing.nodeId());
    assertTrue(missing.isError());
  }

  @Test
  void flagsEachStartWhenThereIsMoreThanOne() {
    Graph graph = graph(List.of(node("s1", NodeKind.START),
        node("s2", NodeKind.START), end("e")),
        List.of(link("s1", "e"), link("s2", "e")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals(List.of("multiple-starts:s1", "multiple-starts:s2"),
        keys(issues));
    assertEquals("s1: o processo deve ter um só Início.",
        issues.get(0).message());
  }

  @Test
  void flagsNodesTheStartNeverReaches() {
    Graph graph = graph(List.of(node("s", NodeKind.START), end("e"),
        node("x", NodeKind.TASK), node("y", NodeKind.TASK),
        node("z", NodeKind.EXCEPTION).attachedTo("y")),
        List.of(link("s", "e"), link("x", "y"), link("z", "e")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertTrue(keys(issues).contains("unreachable:y"));
    assertTrue(keys(issues).contains("unreachable:z"));
    assertFalse(keys(issues).contains("unreachable:x"));
    assertEquals("y não é alcançado a partir do Início.",
        issue(issues, "unreachable:y").message());
  }

  @Test
  void flagsACycleWithoutWayOutToAnEnd() {
    Graph graph = graph(List.of(node("s", NodeKind.START),
        node("m", NodeKind.MERGE), node("a", NodeKind.TASK)),
        List.of(link("s", "m"), link("m", "a"), link("a", "m")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals("a está num ciclo sem saída para um Fim.",
        issue(issues, "no-exit:a").message());
    assertTrue(keys(issues).contains("no-exit:m"));
    assertFalse(keys(issues).contains("no-exit:s"));
  }

  @Test
  void leavesAnnotationsOutOfTheFlow() {
    Graph base = around(node("t", NodeKind.TASK));
    Graph graph = graph(append(base.nodes(), node("n", NodeKind.ANNOTATION)),
        base.edges());

    assertEquals(List.of(), validator.validate(graph));
  }

  @Test
  void flagsEachInvalidEdge() {
    Graph graph = graph(List.of(node("s", NodeKind.START), end("e")),
        List.of(link("s", "e"), link("e", "s")));

    List<ValidationIssue> issues = validator.validate(graph);

    ValidationIssue invalid = issue(issues, "invalid-edge:e-out-s");
    assertEquals("e-out-s", invalid.edgeId());
    assertEquals("Conexão inválida: o bloco de origem não tem saída.",
        invalid.message());
  }

  @Test
  void summarizesTheInnerCanvasOfASubprocessAsAnError() {
    Graph inner = graph(List.of(node("in", NodeKind.TASK)), List.of());
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);

    List<ValidationIssue> issues = validator.validate(around(sub));

    ValidationIssue summary = issue(issues, "inner-issues:p");
    assertTrue(summary.isError());
    assertEquals("p: o canvas interno tem 3 problemas.", summary.message());
    assertEquals("process", summary.field());
  }

  @Test
  void summarizesAnInnerCanvasWithOnlyWarningsAsAWarning() {
    Graph inner = around(node("h", NodeKind.HUMAN_TASK));
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);

    List<ValidationIssue> issues = validator.validate(around(sub));

    ValidationIssue summary = issue(issues, "inner-issues:p");
    assertEquals(Severity.WARNING, summary.severity());
    assertEquals("p: o canvas interno tem 1 problema.", summary.message());
  }

  @Test
  void validatesAnInnerCanvasOnItsOwn() {
    Graph inner = around(node("h", NodeKind.HUMAN_TASK));
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);

    List<ValidationIssue> issues = validator.validateLevel(inner, sub,
        PublishedGraphs.none());

    assertEquals(List.of("incomplete-role:h"), keys(issues));
  }

  @Test
  void ignoresTheProcessFieldOutsideASubprocess() {
    Node task = node("t", NodeKind.TASK).with(NodeField.PROCESS,
        Graph.empty());

    assertEquals(List.of(), validator.validate(around(task)));
  }

  @Test
  void putsTheLaneIssuesFirst() {
    Graph graph = around(node("t", NodeKind.TASK))
        .withLanes(List.of(new Lane("l1", " ")));

    List<ValidationIssue> issues = validator.validate(graph);

    assertEquals(List.of("unnamed-lane:l1"), keys(issues));
  }

  @Test
  void flagsLanesWithoutNameOrWithARepeatedName() {
    List<ValidationIssue> issues = LaneRules.of(List.of(new Lane("l1", ""),
        new Lane("l2", "Compras"), new Lane("l3", " compras ")));

    assertEquals("A raia 1 está sem nome.",
        issue(issues, "unnamed-lane:l1").message());
    ValidationIssue repeated = issue(issues, "duplicate-lane:l3");
    assertEquals("Há mais de uma raia chamada \"compras\".",
        repeated.message());
    assertEquals("l3", repeated.laneId());
    assertEquals(2, issues.size());
  }

  private static List<Node> append(List<Node> nodes, Node extra) {
    List<Node> all = new ArrayList<>(nodes);
    all.add(extra);
    return all;
  }
}
