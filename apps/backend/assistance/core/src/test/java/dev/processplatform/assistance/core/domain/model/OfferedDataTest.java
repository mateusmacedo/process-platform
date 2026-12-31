package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Repetition;

class OfferedDataTest {

  private static final Graph DESIGN = Purchase.graph();

  @Test
  void readsAFieldOfAnEarlierStepWithItsType() {
    assertEquals(new OfferedData("valor", "number", List.of()),
        OfferedData.readBy(DESIGN, Purchase.DECISION, Purchase.REQUEST,
            "valor"));
  }

  @Test
  void readsThePathTakenAsText() {
    assertEquals(new OfferedData("saida", "text", List.of()), OfferedData
        .readBy(DESIGN, Purchase.PAYMENT, Purchase.APPROVAL, "saida"));
  }

  @Test
  void readsWhatASubprocessCalculatesWithoutADeclaredType() {
    assertEquals(new OfferedData("total", "computed", List.of()),
        OfferedData.readBy(calculated(), Purchase.DECISION, Purchase.REQUEST,
            "total"));
  }

  @Test
  void offersWhatASubprocessCalculatesBeyondTheForm() {
    assertEquals(List.of("total"),
        OfferedData.beyondTheForm(calculated(), Purchase.REQUEST));
    assertEquals(List.of(),
        OfferedData.beyondTheForm(DESIGN, Purchase.REQUEST));
  }

  @Test
  void refusesAStepThatDoesNotExist() {
    assertUnknown(DESIGN, "outro", "valor");
  }

  @Test
  void refusesAStepThatLeavesNoData() {
    assertUnknown(DESIGN, Purchase.START, "valor");
  }

  @Test
  void refusesTheDataOfAStepThatRepeats() {
    List<Node> nodes = DESIGN.nodes().stream()
        .map(node -> node.id().equals(Purchase.REQUEST)
            ? node.with(NodeField.REPETITION, new Repetition("parallel", null,
                new Repetition.Source("count", "3"), null))
            : node)
        .toList();

    assertUnknown(Graph.of(nodes, DESIGN.edges()), Purchase.REQUEST, "valor");
  }

  private static Graph calculated() {
    List<Node> nodes = Purchase.graph().nodes().stream()
        .map(node -> node.id().equals(Purchase.REQUEST)
            ? Node.of(node.id(), NodeKind.SUBPROCESS, "Análise").with(
                NodeField.DATA_OUTPUTS,
                List.of(new DataMapping("o1", "total", "etapas.soma.total")))
            : node)
        .toList();
    return Graph.of(nodes, Purchase.graph().edges());
  }

  private static void assertUnknown(Graph design, String nodeId,
      String key) {
    RefusedProposal refused = assertThrows(RefusedProposal.class,
        () -> OfferedData.readBy(design, Purchase.DECISION, nodeId, key));
    assertEquals(SuggestionFailure.UNKNOWN_DATA, refused.reason());
  }
}
