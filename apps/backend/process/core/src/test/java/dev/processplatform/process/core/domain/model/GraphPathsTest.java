package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeKind;

class GraphPathsTest {

  private static final Graph GRAPH = graph(List.of(node("a", NodeKind.TASK),
      node("b", NodeKind.HUMAN_TASK), node("x", NodeKind.EXCEPTION)
          .attachedTo("b"),
      node("y", NodeKind.EXCEPTION).attachedTo("ghost"),
      node("e", NodeKind.END)),
      List.of(link("a", "b"), link("b", "e"), link("ghost", "e"),
          link("x", "nowhere")));

  @Test
  void followsEdgesAndAttachedExceptions() {
    Map<String, List<String>> next = GraphPaths.next(GRAPH);

    assertEquals(List.of("e", "x"), next.get("b"));
    assertEquals(List.of("nowhere"), next.get("x"));
    assertEquals(List.of(), next.get("y"));
  }

  @Test
  void followsTheFlowBackwards() {
    Map<String, List<String>> previous = GraphPaths
        .previous(GraphPaths.next(GRAPH));

    assertEquals(List.of("b"), previous.get("e"));
    assertEquals(List.of("b"), previous.get("x"));
  }

  @Test
  void walksUntilTheStopWithoutGoingPastIt() {
    Map<String, List<String>> next = GraphPaths.next(GRAPH);

    assertEquals(Set.of("a", "b", "e", "x", "nowhere"),
        GraphPaths.walk(List.of("a"), next));
    assertEquals(Set.of("a", "b"), GraphPaths.walk(List.of("a"), next, "b"));
  }

  @Test
  void findsTheNodesThatReachAnEnd() {
    assertEquals(Set.of("a", "b", "e"), GraphPaths.reachingEnd(GRAPH));
  }

  @Test
  void tellsWhetherANodeIsOnACycle() {
    Graph loop = graph(List.of(node("m", NodeKind.MERGE),
        node("t", NodeKind.TASK)), List.of(link("m", "t"), link("t", "m")));

    assertTrue(GraphPaths.isOnCycle("t", GraphPaths.next(loop)));
    assertFalse(GraphPaths.isOnCycle("a", GraphPaths.next(GRAPH)));
    assertFalse(GraphPaths.isOnCycle("ghost", GraphPaths.next(GRAPH)));
  }

  @Test
  void listsWhatMayHaveRunBeforeANode() {
    assertEquals(Set.of("a", "b"), GraphPaths.upstream(GRAPH, "e"));
    assertEquals(Set.of(), GraphPaths.upstream(GRAPH, "ghost"));
  }
}
