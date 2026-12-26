package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.branches;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;

class DataLinksTest {

  private static final Node OBJECT = node("o", NodeKind.DATA_OBJECT);

  private static Optional<ConnectionProblem> reading(Node step) {
    return problem(step, link("o", "x"));
  }

  private static Optional<ConnectionProblem> writing(Node step) {
    return problem(step, link("x", firstOutputOf(step), "o"));
  }

  private static String firstOutputOf(Node step) {
    List<String> outputs = Ports.outputIdsOf(step);
    return outputs.isEmpty() ? Ports.SINGLE_OUTPUT : outputs.get(0);
  }

  private static Optional<ConnectionProblem> problem(Node step, Edge edge) {
    return ConnectionProblem.of(graph(List.of(OBJECT, step), List.of(edge)),
        edge);
  }

  @ParameterizedTest
  @EnumSource(names = {"TASK", "HUMAN_TASK", "APPROVAL", "AUTOMATED_TASK",
      "SEND_MESSAGE", "RECEIVE_TASK", "SUBPROCESS", "FOR_EACH"})
  void anActivityReadsAndWrites(NodeKind kind) {
    assertEquals(Optional.empty(), reading(node("x", kind)));
    assertEquals(Optional.empty(), writing(node("x", kind)));
  }

  @ParameterizedTest
  @EnumSource(names = {"START", "WAIT_EVENT", "TIMER", "EXCEPTION"})
  void anEventThatCatchesOnlyWrites(NodeKind kind) {
    assertEquals(Optional.empty(), writing(node("x", kind)));
    assertEquals(Optional.of(ConnectionProblem.DATA_WRITE_ONLY),
        reading(node("x", kind)));
  }

  @ParameterizedTest
  @EnumSource(names = {"THROW_EVENT", "END"})
  void anEventThatThrowsOnlyReads(NodeKind kind) {
    assertEquals(Optional.empty(), reading(node("x", kind)));
    assertEquals(Optional.of(ConnectionProblem.DATA_READ_ONLY),
        writing(node("x", kind)));
  }

  @ParameterizedTest
  @EnumSource(names = {"DECISION", "MERGE", "INCLUSIVE_SPLIT",
      "INCLUSIVE_JOIN", "PARALLEL_SPLIT", "PARALLEL_JOIN", "LOOP",
      "ANNOTATION", "DATA_OBJECT"})
  void nothingElseLinksToAnObject(NodeKind kind) {
    assertEquals(Optional.of(ConnectionProblem.DATA_END),
        reading(node("x", kind)));
    assertEquals(Optional.of(ConnectionProblem.DATA_END),
        writing(node("x", kind)));
  }

  @Test
  void anyRealOutputOfTheStepWritesTheObject() {
    Node approval = node("x", NodeKind.APPROVAL);

    assertEquals(Optional.empty(),
        problem(approval, link("x", Ports.REJECTED, "o")));
    assertEquals(Optional.of(ConnectionProblem.UNKNOWN_OUTPUT),
        problem(approval, link("x", "ghost", "o")));
  }

  @Test
  void refusesAnotherInputThanTheOnlyOne() {
    Edge edge = new Edge("e1", "o", Ports.SINGLE_OUTPUT, "x", "side", null);

    assertEquals(Optional.of(ConnectionProblem.UNKNOWN_INPUT),
        problem(node("x", NodeKind.TASK), edge));
  }

  @Test
  void refusesTheSameLinkTwiceEvenFromAnotherOutput() {
    Edge first = link("x", Ports.APPROVED, "o");
    Edge second = link("x", Ports.REJECTED, "o");
    Edge reading = link("o", "x");
    Graph graph = graph(List.of(OBJECT, node("x", NodeKind.APPROVAL)),
        List.of(first, second, reading));

    assertEquals(Optional.of(ConnectionProblem.DUPLICATE),
        ConnectionProblem.of(graph, second));
    assertEquals(Optional.empty(), ConnectionProblem.of(graph, reading));
  }

  @Test
  void aDataLinkDoesNotTakeTheOutputNorTheInputOfTheFlow() {
    Node task = node("t", NodeKind.TASK);
    Node decision = node("x", NodeKind.DECISION).with(NodeField.BRANCHES,
        branches("yes"));
    Edge flow = link("t", "x");
    Graph graph = graph(List.of(OBJECT, task, decision, node("s",
        NodeKind.START)),
        List.of(link("t", "o"), link("o", "t"), flow, link("s", "t")));

    for (Edge edge : graph.edges()) {
      assertEquals(Optional.empty(), ConnectionProblem.of(graph, edge));
    }
  }
}
