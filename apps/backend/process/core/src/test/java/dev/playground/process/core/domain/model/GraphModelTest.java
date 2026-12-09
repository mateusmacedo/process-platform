package dev.playground.process.core.domain.model;

import static dev.playground.process.core.domain.model.TestGraphs.link;
import static dev.playground.process.core.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GraphModelTest {

  @Test
  void nodeDataKeepsOnlyTheFieldsThatHaveAValue() {
    NodeData data = NodeData.empty().with(NodeField.ROLE, "Analista")
        .with(NodeField.AUTOMATIC, true);

    assertTrue(data.has(NodeField.ROLE));
    assertEquals("Analista", data.text(NodeField.ROLE));
    assertEquals(Boolean.TRUE, data.flag(NodeField.AUTOMATIC));
    assertFalse(data.without(NodeField.ROLE).has(NodeField.ROLE));
    assertNull(data.get(NodeField.GOAL));
  }

  @Test
  void nodeDataReadsEachKindOfValue() {
    Graph inner = Graph.empty();
    CalledProcess called = new CalledProcess("p", "Pagar", 1);
    Schedule schedule = new Schedule("daily", "09:00", null, null, null,
        false);
    NodeData data = new NodeData(Map.of(NodeField.DUE_IN,
        new Duration(1, "hours"), NodeField.SCHEDULE, schedule,
        NodeField.PROCESS, inner, NodeField.CALLED, called,
        NodeField.DATA_INPUTS, List.of(new DataMapping("i", "a", "1.0")),
        NodeField.DATA_OUTPUTS, List.of(new DataMapping("o", "b", "2.0")),
        NodeField.FIELDS, List.of(StepField.of("f", "F", "text"))));

    assertEquals(new Duration(1, "hours"), data.duration(NodeField.DUE_IN));
    assertEquals(schedule, data.schedule());
    assertEquals(inner, data.process());
    assertEquals(called, data.called());
    assertEquals("a", data.dataInputs().get(0).key());
    assertEquals("b", data.dataOutputs().get(0).key());
    assertEquals("f", data.fields().get(0).id());
    assertEquals(List.of(), data.branches());
  }

  @Test
  void nodeDataRefusesAValueOfAnotherType() {
    NodeData data = NodeData.empty();
    List<String> branches = List.of("Sim");

    assertThrows(IllegalArgumentException.class,
        () -> data.with(NodeField.DUE_IN, "48 horas"));
    assertThrows(IllegalArgumentException.class,
        () -> data.with(NodeField.BRANCHES, branches));
    assertThrows(NullPointerException.class,
        () -> data.with(NodeField.ROLE, null));
  }

  @Test
  void nodeIsNamedByItsTitleOrByItsKind() {
    assertEquals("Revisar", Node.of("n", NodeKind.TASK, " Revisar ").name());
    assertEquals("Aprovação", Node.of("n", NodeKind.APPROVAL, "  ").name());
  }

  @Test
  void nodeChangesItsLaneParentAndData() {
    Node node = node("x", NodeKind.EXCEPTION).inLane("l1").attachedTo("t")
        .withData(NodeData.empty().with(NodeField.INTERRUPTING, false));

    assertEquals("l1", node.laneId());
    assertEquals("t", node.parentId());
    assertEquals(Boolean.FALSE, node.data().flag(NodeField.INTERRUPTING));
    assertEquals(NodeTypes.of(NodeKind.EXCEPTION), node.type());
  }

  @Test
  void edgeWithoutPortsUsesTheSingleOutputAndTheInput() {
    Edge edge = new Edge("e", "a", null, "b", null, null);

    assertEquals(Ports.SINGLE_OUTPUT, edge.outputPort());
    assertEquals(Ports.INPUT, edge.inputPort());
    assertEquals("yes", Edge.of("e", "a", "yes", "b").outputPort());
  }

  @Test
  void graphFindsNodesAndTheirEdges() {
    Graph graph = Graph.of(List.of(node("a", NodeKind.TASK),
        node("b", NodeKind.TASK)), List.of(link("a", "b")));

    assertEquals("a", graph.node("a").get().id());
    assertTrue(graph.node("z").isEmpty());
    assertEquals(1, graph.edgesOutOf("a").size());
    assertEquals(0, graph.edgesInto("a").size());
    assertEquals(1, graph.edgesInto("b").size());
    assertEquals(List.of(new Lane("l", "Raia")),
        graph.withLanes(List.of(new Lane("l", "Raia"))).lanes());
  }

  @Test
  void idsAreNeverBlank() {
    assertThrows(IllegalArgumentException.class, () -> new ProcessId(" "));
    assertThrows(IllegalArgumentException.class,
        () -> new WorkspaceId(""));
    assertThrows(IllegalArgumentException.class, () -> new PersonId(" "));
    assertThrows(IllegalArgumentException.class,
        () -> new DraftRevisionId(""));
    assertEquals("p", new ProcessId("p").value());
  }

  @Test
  void publishedGraphsFindOnlyTheVersionsGiven() {
    VersionRef ref = new VersionRef("p", 1);
    PublishedGraphs published = PublishedGraphs.of(Map.of(ref,
        Graph.empty()));

    assertTrue(published.find(ref).isPresent());
    assertTrue(published.find(new VersionRef("p", 2)).isEmpty());
    assertTrue(PublishedGraphs.none().find(ref).isEmpty());
  }
}
