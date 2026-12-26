package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;

class UndeclaredLoopRuleTest {

  private static Node decision(String id) {
    return node(id, NodeKind.DECISION).with(NodeField.BRANCHES,
        List.of(Branch.named("again", "De novo"), Branch.named("done",
            "Pronto")));
  }

  private static Node loop(String id) {
    return node(id, NodeKind.LOOP).with(NodeField.MAX_PASSES, 3.0);
  }

  /** O ciclo pela Convergência, com a etapa dada entre ela e a decisão. */
  private static Graph throughAMerge(Node step, Node decision) {
    return graph(
        List.of(node("s", NodeKind.START), node("m", NodeKind.MERGE), step,
            decision, end("e")),
        List.of(link("s", "m"), link("m", step.id()), link(step.id(), "d"),
            link("d", "again", "m"), link("d", "done", "e")));
  }

  @Test
  void acceptsTheWayBackThroughAMergeWhenAPersonActsInTheCycle() {
    Graph graph = throughAMerge(node("t", NodeKind.TASK),
        automatic(decision("d")));

    assertEquals(List.of(), UndeclaredLoopRule.of(graph));
  }

  @Test
  void pointsAtTheWayBackOfACycleInWhichNothingWaits() {
    Graph graph = throughAMerge(node("t", NodeKind.AUTOMATED_TASK),
        automatic(decision("d")));

    List<ValidationIssue> issues = UndeclaredLoopRule.of(graph);

    assertEquals(List.of("undeclared-loop:d-again-m"), keys(issues));
    assertEquals("d: a conexão para \"m\" fecha um ciclo em que nada espera"
        + " uma pessoa nem um prazo. Ponha no caminho da volta uma etapa de"
        + " pessoa ou um Temporizador, ou troque a Convergência \"m\" por um"
        + " Laço.", issues.get(0).message());
    assertEquals("d-again-m", issues.get(0).edgeId());
    assertEquals(Severity.ERROR, issues.get(0).severity());
  }

  @Test
  void pointsAtTheCycleThatCanAvoidTheStepThatWaits() {
    Node pick = automatic(node("p", NodeKind.DECISION).with(
        NodeField.BRANCHES,
        List.of(Branch.named("ask", "Perguntar"), Branch.named("skip",
            "Seguir"))));
    Graph graph = graph(
        List.of(node("s", NodeKind.START), node("m", NodeKind.MERGE), pick,
            node("t", NodeKind.TASK), node("j", NodeKind.MERGE),
            automatic(decision("d")), end("e")),
        List.of(link("s", "m"), link("m", "p"), link("p", "ask", "t"),
            link("p", "skip", "j"), link("t", "j"), link("j", "d"),
            link("d", "again", "m"), link("d", "done", "e")));

    assertEquals(List.of("undeclared-loop:d-again-m"),
        keys(UndeclaredLoopRule.of(graph)));
  }

  @Test
  void pointsAtTheConnectionBackToAJoin() {
    Graph graph = graph(
        List.of(node("s", NodeKind.START),
            node("j", NodeKind.INCLUSIVE_JOIN), node("t", NodeKind.TASK),
            decision("d"), end("e")),
        List.of(link("s", "j"), link("j", "t"), link("t", "d"),
            link("d", "again", "j"), link("d", "done", "e")));

    List<ValidationIssue> issues = UndeclaredLoopRule.of(graph);

    assertEquals(List.of("undeclared-loop:d-again-j"), keys(issues));
    assertEquals("d: a conexão para \"j\" fecha um ciclo sem um Laço."
        + " A volta entra por uma Convergência ou por um Laço.",
        issues.get(0).message());
  }

  @Test
  void leavesOutTheSecondConnectionIntoAStepWithASingleInput() {
    Graph graph = graph(
        List.of(node("s", NodeKind.START), node("t", NodeKind.TASK),
            decision("d"), end("e")),
        List.of(link("s", "t"), link("t", "d"), link("d", "again", "t"),
            link("d", "done", "e")));

    assertEquals(List.of(), UndeclaredLoopRule.of(graph));
  }

  @Test
  void acceptsACycleThatPassesThroughALoop() {
    Graph graph = graph(
        List.of(node("s", NodeKind.START), loop("l"),
            node("t", NodeKind.TASK), decision("d"), end("e")),
        List.of(link("s", "l"), link("l", Ports.NEXT, "t"), link("t", "d"),
            link("d", "again", "l"), link("d", "done", "e"),
            link("l", Ports.EXHAUSTED, "e")));

    assertEquals(List.of(), UndeclaredLoopRule.of(graph));
    assertEquals(List.of(), new GraphValidator(new FakeExpressions())
        .validate(graph));
  }

  @Test
  void followsTheExceptionAttachedToAStep() {
    Node failure = node("x", NodeKind.EXCEPTION).attachedTo("a");
    Graph graph = graph(
        List.of(node("s", NodeKind.START), node("m", NodeKind.MERGE),
            node("a", NodeKind.AUTOMATED_TASK), failure, end("e")),
        List.of(link("s", "m"), link("m", "a"), link("a", "e"),
            link("x", "m")));

    assertEquals(List.of("undeclared-loop:x-out-m"),
        keys(UndeclaredLoopRule.of(graph)));
  }

  @Test
  void leavesOutTheInvalidConnectionsAndAnnotations() {
    Edge fromEnd = new Edge("from-end", "e", null, "t", Ports.INPUT, null);
    Graph graph = graph(
        List.of(node("s", NodeKind.START), node("t", NodeKind.TASK),
            end("e"), node("n", NodeKind.ANNOTATION)),
        List.of(link("s", "t"), link("t", "e"), fromEnd));

    assertEquals(List.of(), UndeclaredLoopRule.of(graph));
  }

  @Test
  void findsACycleTheStartDoesNotReach() {
    Graph graph = graph(
        List.of(node("s", NodeKind.START), end("e"),
            node("a", NodeKind.TASK), node("b", NodeKind.TASK)),
        List.of(link("s", "e"), link("a", "b"), link("b", "a")));

    assertEquals(List.of("undeclared-loop:b-out-a"),
        keys(UndeclaredLoopRule.of(graph)));
  }
}
