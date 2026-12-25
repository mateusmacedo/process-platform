package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;

/**
 * O lugar da borda em que a pessoa prende a ligação é apresentação e não muda
 * o resumo da versão.
 *
 * <p>
 * NOTE: o núcleo não lê o documento do painel. Que o documento com o lugar e
 * o sem ele dão o mesmo grafo está no {@code EdgeAnchorsDocumentTest} da lib
 * {@code process-document}; aqui fica fixo o que o resumo lê desse grafo.
 */
class EdgeAnchorsHashTest {

  private static Graph processWith(Edge flow) {
    return graph(List.of(Node.of("s", NodeKind.START, "Início"), Node.of("t",
        NodeKind.TASK, "Conferir")), List.of(flow));
  }

  private static Edge flowNamed(String label) {
    return new Edge("e1", "s", "out", "t", "in", label);
  }

  /** O texto e o resumo foram escritos à mão a partir da forma publicada. */
  @Test
  void theFlowHasNoPlaceForTheAnchorsInTheTextNorInTheHash() {
    Graph graph = processWith(flowNamed("Pedido recebido"));

    assertEquals("{\"edges\":[{\"id\":\"e1\",\"label\":\"Pedido recebido\","
        + "\"source\":\"s\",\"sourcePort\":\"out\",\"target\":\"t\","
        + "\"targetPort\":\"in\"}],\"format\":1,\"lanes\":[],\"nodes\":["
        + "{\"data\":{},\"id\":\"s\",\"kind\":\"start\","
        + "\"label\":\"Início\"},{\"data\":{},\"id\":\"t\","
        + "\"kind\":\"task\",\"label\":\"Conferir\"}]}",
        CanonicalGraph.text(graph));
    assertEquals(
        "d870ffb5134bff43b273d3b075a5a28f3481e832035e66ef6ad3a0f938232998",
        GraphHash.of(graph).value());
  }

  @Test
  void theSameFlowDrawnTwiceHasTheSameHash() {
    Graph before = processWith(flowNamed("Pedido recebido"));
    Graph after = processWith(flowNamed("Pedido recebido"));

    assertEquals(GraphHash.of(before), GraphHash.of(after));
  }

  @Test
  void aChangeInTheFlowItselfStillChangesTheHash() {
    Graph before = processWith(flowNamed("Pedido recebido"));
    Graph renamed = processWith(flowNamed("Pedido conferido"));

    assertNotEquals(GraphHash.of(before), GraphHash.of(renamed));
  }
}
