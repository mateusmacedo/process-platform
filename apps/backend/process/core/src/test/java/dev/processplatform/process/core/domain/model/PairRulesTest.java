package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.branches;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class PairRulesTest {

  private static final Node SPLIT = node("p", NodeKind.PARALLEL_SPLIT)
      .with(NodeField.BRANCHES, branches("a", "b"));
  private static final Node JOIN = node("j", NodeKind.PARALLEL_JOIN)
      .with(NodeField.PAIR_ID, "p");

  @Test
  void acceptsAParallelBlockWhoseBranchesMeetAtTheJoin() {
    Graph graph = block(List.of(link("p", "a", "ta"), link("ta", "j"),
        link("p", "b", "tb"), link("tb", "j")));

    assertEquals(List.of(), PairRules.of(graph));
    assertEquals(List.of(), ParallelJumpRule.of(graph));
  }

  @Test
  void asksAJoinToPointToItsSplit() {
    Graph graph = graph(List.of(SPLIT, node("j1", NodeKind.PARALLEL_JOIN),
        node("j2", NodeKind.INCLUSIVE_JOIN).with(NodeField.PAIR_ID, "p"),
        node("j3", NodeKind.PARALLEL_JOIN).with(NodeField.PAIR_ID, "nope")),
        List.of());

    List<ValidationIssue> issues = PairRules.of(graph);

    assertEquals("j1 não indica a abertura correspondente.",
        issue(issues, "missing-pair:j1").message());
    assertEquals("j2 aponta uma abertura que não existe mais ou é de outro "
        + "tipo.", issue(issues, "invalid-pair:j2").message());
    assertEquals("pairId", issue(issues, "invalid-pair:j3").field());
  }

  @Test
  void refusesTwoJoinsOnTheSameSplit() {
    Graph graph = graph(List.of(SPLIT, JOIN,
        node("j2", NodeKind.PARALLEL_JOIN).with(NodeField.PAIR_ID, "p")),
        List.of());

    ValidationIssue duplicate = issue(PairRules.of(graph),
        "duplicate-pair:j2");

    assertEquals("p já está associada a outra sincronização.",
        duplicate.message());
  }

  @Test
  void flagsABranchThatGoesBackToTheSplit() {
    Graph graph = graph(List.of(node("m", NodeKind.MERGE), SPLIT, JOIN,
        node("ta", NodeKind.TASK), node("tb", NodeKind.TASK)),
        List.of(link("m", "p"), link("p", "a", "ta"), link("ta", "m"),
            link("p", "b", "tb"), link("tb", "j")));

    List<ValidationIssue> issues = PairRules.of(graph);

    assertEquals(List.of("loops-back:p:a"), keys(issues));
    assertEquals("p: o ramo \"Ramo a\" volta à abertura antes de "
        + "sincronizar.", issues.get(0).message());
    assertEquals("a", issues.get(0).itemId());
  }

  @Test
  void flagsABranchThatEndsBeforeTheJoin() {
    Graph graph = block(List.of(link("p", "a", "ta"), link("ta", "e"),
        link("p", "b", "tb"), link("tb", "j")));

    List<ValidationIssue> issues = PairRules.of(graph);

    assertEquals(List.of("ends-early:p:a"), keys(issues));
    assertEquals("p: o ramo \"Ramo a\" encerra o processo antes de j.",
        issues.get(0).message());
  }

  @Test
  void flagsABranchThatNeverReachesTheJoin() {
    Graph graph = block(List.of(link("p", "a", "ta"), link("p", "b", "tb"),
        link("tb", "j")));

    List<ValidationIssue> issues = PairRules.of(graph);

    assertEquals(List.of("misses-sync:p:a"), keys(issues));
    assertEquals("p: o ramo \"Ramo a\" não chega a j.",
        issues.get(0).message());
  }

  @Test
  void leavesAnUnlinkedBranchToTheNodeRules() {
    Graph graph = block(List.of(link("p", "b", "tb"), link("tb", "j")));

    assertEquals(List.of(), PairRules.of(graph));
    assertEquals(List.of(), ParallelJumpRule.of(graph));
  }

  @Test
  void flagsBothEdgesWhereTwoParallelBranchesMeetBeforeTheJoin() {
    Graph graph = block(List.of(link("p", "a", "ta"), link("ta", "m"),
        link("p", "b", "tb"), link("tb", "m"), link("m", "j")),
        node("m", NodeKind.MERGE));

    List<ValidationIssue> issues = ParallelJumpRule.of(graph);

    assertEquals(List.of("parallel-jump:ta-out-m", "parallel-jump:tb-out-m"),
        keys(issues));
    ValidationIssue jump = issues.get(0);
    assertEquals("p: a conexão leva o ramo \"Ramo a\" para dentro do ramo "
        + "\"Ramo b\" antes de j.", jump.message());
    assertEquals("ta-out-m", jump.edgeId());
    assertNull(jump.nodeId());
  }

  @Test
  void findsTheJumpOfAnInnerBlockInsideAnOuterOne() {
    Node outer = node("o", NodeKind.PARALLEL_SPLIT).with(NodeField.BRANCHES,
        branches("x", "y"));
    Node outerJoin = node("oj", NodeKind.PARALLEL_JOIN).with(NodeField.PAIR_ID,
        "o");
    List<Node> nodes = new ArrayList<>(block(List.of()).nodes());
    nodes.addAll(List.of(outer, outerJoin, node("m", NodeKind.MERGE)));
    Graph graph = graph(nodes, List.of(link("o", "x", "p"),
        link("o", "y", "oj"), link("p", "a", "ta"), link("ta", "m"),
        link("p", "b", "tb"), link("tb", "m"), link("m", "j"),
        link("j", "oj")));

    List<ValidationIssue> issues = ParallelJumpRule.of(graph);

    assertEquals(2, issues.size());
  }

  @Test
  void leavesInclusiveBlocksOutOfTheJumpRule() {
    Node split = node("p", NodeKind.INCLUSIVE_SPLIT).with(NodeField.BRANCHES,
        branches("a", "b"));
    Node join = node("j", NodeKind.INCLUSIVE_JOIN).with(NodeField.PAIR_ID,
        "p");
    Graph graph = graph(List.of(split, join, node("ta", NodeKind.TASK),
        node("tb", NodeKind.TASK), node("m", NodeKind.MERGE)),
        List.of(link("p", "a", "ta"), link("ta", "m"), link("p", "b", "tb"),
            link("tb", "m"), link("m", "j")));

    assertEquals(List.of(), ParallelJumpRule.of(graph));
  }

  @Test
  void validatorReportsTheJumpAfterThePairRules() {
    Graph graph = block(List.of(link("s", "p"), link("p", "a", "ta"),
        link("ta", "m"), link("p", "b", "tb"), link("tb", "m"),
        link("m", "j"), link("j", "e")), node("m", NodeKind.MERGE));

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(graph);

    assertEquals(List.of("few-inputs:j", "parallel-jump:ta-out-m",
        "parallel-jump:tb-out-m"), keys(issues));
  }

  private static Graph block(List<Edge> edges, Node... extra) {
    List<Node> nodes = new ArrayList<>(List.of(node("s", NodeKind.START),
        SPLIT, JOIN, node("ta", NodeKind.TASK), node("tb", NodeKind.TASK),
        end("e")));
    nodes.addAll(List.of(extra));
    return graph(nodes, edges);
  }
}
