package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class GraphPathsAlwaysBeforeTest {

  @Test
  void keepsEveryStepOfAStraightLine() {
    Graph line = graph(
        List.of(node("s", NodeKind.START), node("a", NodeKind.HUMAN_TASK),
            node("b", NodeKind.TASK)),
        List.of(link("s", "a"), link("a", "b")));

    assertEquals(Set.of("s", "a"), GraphPaths.alwaysBefore(line, "b"));
  }

  @Test
  void leavesOutTheStepOfOnlyOneSideOfADecision() {
    Graph one = graph(
        List.of(node("s", NodeKind.START), node("d", NodeKind.DECISION),
            node("a", NodeKind.HUMAN_TASK), node("m", NodeKind.MERGE)),
        List.of(link("s", "d"), link("d", "b1", "a"), link("d", "b2", "m"),
            link("a", "m")));

    assertEquals(Set.of("s", "d"), GraphPaths.alwaysBefore(one, "m"));
    assertEquals(Set.of("s", "d"), GraphPaths.alwaysBefore(one, "a"));
  }

  @Test
  void addsUpEveryPathOfAParallelJoin() {
    Graph parallel = fork(NodeKind.PARALLEL_SPLIT, NodeKind.PARALLEL_JOIN);

    assertEquals(Set.of("s", "p", "a", "b"),
        GraphPaths.alwaysBefore(parallel, "j"));
  }

  @Test
  void keepsOnlyWhatIsCommonToAnInclusiveJoin() {
    Graph inclusive = fork(NodeKind.INCLUSIVE_SPLIT, NodeKind.INCLUSIVE_JOIN);

    assertEquals(Set.of("s", "p"), GraphPaths.alwaysBefore(inclusive, "j"));
  }

  @Test
  void doesNotCountTheHostOfABoundaryEvent() {
    Graph boundary = graph(
        List.of(node("s", NodeKind.START), node("a", NodeKind.TASK),
            node("x", NodeKind.EXCEPTION).attachedTo("a"),
            node("h", NodeKind.TASK), node("m", NodeKind.MERGE)),
        List.of(link("s", "a"), link("x", "h"), link("h", "m"),
            link("a", "m")));

    assertEquals(Set.of("s", "x"), GraphPaths.alwaysBefore(boundary, "h"));
    assertEquals(Set.of("s"), GraphPaths.alwaysBefore(boundary, "m"));
  }

  @Test
  void settlesTheStepsOfALoop() {
    Graph loop = graph(
        List.of(node("s", NodeKind.START), node("m", NodeKind.MERGE),
            node("t", NodeKind.HUMAN_TASK), node("d", NodeKind.DECISION),
            node("e", NodeKind.END)),
        List.of(link("s", "m"), link("m", "t"), link("t", "d"),
            link("d", "again", "m"), link("d", "done", "e")));

    assertEquals(Set.of("s", "m"), GraphPaths.alwaysBefore(loop, "t"));
    assertEquals(Set.of("s", "m", "t", "d"),
        GraphPaths.alwaysBefore(loop, "e"));
  }

  @Test
  void takesASubprocessAsOneStepOfTheOpenLevel() {
    Graph inside = graph(List.of(node("inner", NodeKind.TASK)), List.of());
    Graph level = graph(
        List.of(node("s", NodeKind.START),
            node("sub", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inside),
            node("b", NodeKind.TASK)),
        List.of(link("s", "sub"), link("sub", "b")));

    assertEquals(Set.of("s", "sub"), GraphPaths.alwaysBefore(level, "b"));
  }

  @Test
  void knowsNothingBeforeAStepThatDoesNotExist() {
    Graph line = graph(List.of(node("s", NodeKind.START)), List.of());

    assertEquals(Set.of(), GraphPaths.alwaysBefore(line, "ghost"));
  }

  private static Graph fork(NodeKind split, NodeKind join) {
    return graph(
        List.of(node("s", NodeKind.START), node("p", split),
            node("a", NodeKind.TASK), node("b", NodeKind.TASK),
            node("j", join)),
        List.of(link("s", "p"), link("p", "o1", "a"), link("p", "o2", "b"),
            link("a", "j"), link("b", "j")));
  }
}
