package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.branches;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class ConnectionProblemTest {

  private static final List<Node> NODES = List.of(node("s", NodeKind.START),
      node("a", NodeKind.TASK), node("b", NodeKind.TASK),
      node("m", NodeKind.MERGE), node("d", NodeKind.DECISION)
          .with(NodeField.BRANCHES, branches("yes", "no")),
      end("e"));

  @Test
  void acceptsAnEdgeBetweenAnOutputAndAnInput() {
    Edge edge = link("s", "a");

    assertEquals(Optional.empty(), problemOf(edge));
  }

  @Test
  void refusesAnEdgeToANodeThatDoesNotExist() {
    assertEquals(Optional.of(ConnectionProblem.UNKNOWN_BLOCK),
        problemOf(link("s", "ghost")));
    assertEquals(Optional.of(ConnectionProblem.UNKNOWN_BLOCK),
        problemOf(link("ghost", "a")));
  }

  @Test
  void refusesAnEdgeFromANodeToItself() {
    assertEquals(Optional.of(ConnectionProblem.SELF),
        problemOf(link("a", "a")));
  }

  @Test
  void refusesAnEdgeOutOfANodeWithoutOutput() {
    assertEquals(Optional.of(ConnectionProblem.NO_OUTPUT),
        problemOf(link("e", "a")));
  }

  @Test
  void refusesAnOutputTheNodeDoesNotHave() {
    assertEquals(Optional.of(ConnectionProblem.UNKNOWN_OUTPUT),
        problemOf(link("d", "maybe", "a")));
  }

  @Test
  void refusesAnEdgeIntoANodeWithoutInput() {
    assertEquals(Optional.of(ConnectionProblem.NO_INPUT),
        problemOf(link("a", "s")));
  }

  @Test
  void refusesAnInputThatIsNotTheEntry() {
    Edge edge = new Edge("e1", "s", null, "a", "side", null);

    assertEquals(Optional.of(ConnectionProblem.UNKNOWN_INPUT),
        problemOf(edge));
  }

  @Test
  void refusesTheSameEdgeTwice() {
    Edge first = link("s", "a");
    Edge second = new Edge("again", "s", null, "a", null, null);
    Graph graph = graph(NODES, List.of(first, second));

    assertEquals(Optional.of(ConnectionProblem.DUPLICATE),
        ConnectionProblem.of(graph, second));
  }

  @Test
  void refusesASecondEdgeOutOfTheSameOutput() {
    Graph graph = graph(NODES, List.of(link("a", "b"), link("a", "m")));

    assertEquals(Optional.of(ConnectionProblem.OUTPUT_TAKEN),
        ConnectionProblem.of(graph, link("a", "m")));
  }

  @Test
  void acceptsManyEdgesOutOfAStartAndOfAnEventGateway() {
    for (NodeKind kind : List.of(NodeKind.START, NodeKind.EVENT_GATEWAY)) {
      List<Node> nodes = new ArrayList<>(NODES);
      nodes.add(node("x", kind));
      Graph graph = graph(nodes, List.of(link("x", "a"), link("x", "b")));

      assertEquals(Optional.empty(),
          ConnectionProblem.of(graph, link("x", "b")), kind.value());
    }
  }

  @Test
  void aStartWithManyEdgesStillRespectsTheLimitOfTheTarget() {
    Graph graph = graph(NODES,
        List.of(link("s", "a"), link("s", "b"), link("d", "yes", "b")));

    assertEquals(Optional.of(ConnectionProblem.INPUT_TAKEN),
        ConnectionProblem.of(graph, link("s", "b")));
  }

  @Test
  void refusesASecondEdgeIntoANodeThatAcceptsOne() {
    Graph graph = graph(NODES, List.of(link("s", "a"),
        link("d", "yes", "a")));

    assertEquals(Optional.of(ConnectionProblem.INPUT_TAKEN),
        ConnectionProblem.of(graph, link("d", "yes", "a")));
  }

  @Test
  void acceptsManyEdgesIntoAGatheringNode() {
    Graph graph = graph(NODES, List.of(link("a", "m"), link("b", "m")));

    assertEquals(Optional.empty(), ConnectionProblem.of(graph,
        link("b", "m")));
    assertEquals("já existe a mesma conexão.",
        ConnectionProblem.DUPLICATE.text());
  }

  private static Optional<ConnectionProblem> problemOf(Edge edge) {
    return ConnectionProblem.of(graph(NODES, List.of(edge)), edge);
  }
}
