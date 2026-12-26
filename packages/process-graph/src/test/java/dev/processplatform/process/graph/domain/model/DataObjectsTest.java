package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.branches;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class DataObjectsTest {

  private static final Lane LANE = new Lane("l1", "Compras");

  /**
   * Um desenho com ramo, exceção, subprocesso e etapas do mesmo título, que
   * ganham a chave pela ordem dos nós.
   */
  private static Graph drawing(Graph inner) {
    return graph(List.of(node("s", NodeKind.START),
        Node.of("a", NodeKind.HUMAN_TASK, "Conferir").inLane("l1"),
        node("x", NodeKind.EXCEPTION).attachedTo("a"),
        node("d", NodeKind.DECISION).with(NodeField.BRANCHES,
            branches("yes", "no")),
        Node.of("b", NodeKind.HUMAN_TASK, "Conferir"),
        node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner),
        end("e"), end("f")),
        List.of(link("s", "a"), link("a", "d"), link("d", "yes", "b"),
            link("d", "no", "p"), link("b", "e"), link("p", "e"),
            link("x", "f")))
        .withLanes(List.of(LANE));
  }

  /** O mesmo desenho, com um objeto antes de tudo e uma ligação por etapa. */
  private static Graph withObjects(Graph drawing) {
    List<Node> nodes = new ArrayList<>();
    nodes.add(node("o", NodeKind.DATA_OBJECT));
    nodes.addAll(drawing.nodes());
    nodes.add(node("solto", NodeKind.DATA_OBJECT));
    List<Edge> edges = new ArrayList<>();
    for (Node step : drawing.nodes()) {
      edges.add(link(step.id(), "o"));
      edges.add(link("o", step.id()));
    }
    edges.addAll(drawing.edges());
    return new Graph(nodes, edges, drawing.lanes(), drawing.declarations());
  }

  private static RunLevel planOf(Graph drawing) {
    return RunLevel.of(drawing, PublishedGraphs.none(), Semantics.CURRENT);
  }

  @Test
  void theCompiledPlanIsTheSameWithAndWithoutDataObjects() {
    Graph drawing = drawing(around(node("t", NodeKind.TASK)));

    assertEquals(planOf(drawing), planOf(withObjects(drawing)));
  }

  /** A etapa guarda o nó como foi desenhado; o que ela executa é o nível. */
  @Test
  void theCompiledInnerCanvasIsTheSameWithAndWithoutDataObjects() {
    Graph inner = around(node("t", NodeKind.TASK));

    RunStep plain = planOf(drawing(inner)).step("p").orElseThrow();
    RunStep documented = planOf(drawing(withObjects(inner))).step("p")
        .orElseThrow();

    assertEquals(plain.inner(), documented.inner());
    assertEquals(3, documented.inner().steps().size());
  }

  @Test
  void theFlowOfADrawingWithoutObjectsIsTheDrawingItself() {
    Graph drawing = around(node("t", NodeKind.TASK));

    assertSame(drawing, DataObjects.flowOf(drawing));
  }

  @Test
  void theFlowKeepsTheOrderTheLanesAndTheDeclarations() {
    Graph drawing = drawing(Graph.empty());

    assertEquals(drawing, DataObjects.flowOf(withObjects(drawing)));
  }

  @Test
  void aLinkIsOfDataWhenEitherEndIsAnObject() {
    Node object = node("o", NodeKind.DATA_OBJECT);
    Node step = node("t", NodeKind.TASK);

    assertTrue(DataObjects.link(object, step));
    assertTrue(DataObjects.link(step, object));
    assertTrue(DataObjects.link(object, object));
    assertFalse(DataObjects.link(step, step));
  }
}
