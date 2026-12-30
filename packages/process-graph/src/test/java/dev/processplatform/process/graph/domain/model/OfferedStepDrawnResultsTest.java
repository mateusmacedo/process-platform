package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class OfferedStepDrawnResultsTest {

  private static final List<StepField> FIELDS = List
      .of(StepField.of("f", "Motivo", StepField.CHOICE).withKey("motivo"));

  private static Map<String, List<StepField>> of(Node... nodes) {
    return OfferedStep.drawnResults(graph(List.of(nodes), List.of()),
        Semantics.CURRENT, TestActivities.catalog());
  }

  @Test
  void offersTheDrawnFieldsByTheKeyOfTheBlock() {
    Node task = node("t", NodeKind.TASK).with(NodeField.KEY, "pedido")
        .with(NodeField.FIELDS, FIELDS);

    assertEquals(Map.of("pedido", FIELDS),
        of(node("s", NodeKind.START), task));
  }

  @Test
  void offersNothingOfTheBlockThatGivesBackTheOutputOfAnActivity() {
    Node request = TestActivities.request("a")
        .with(NodeField.KEY, "consulta").with(NodeField.FIELDS, FIELDS);

    assertEquals(Map.of(), of(request));
  }

  @Test
  void offersNothingOfTheMessageThatThePlatformPublishes() {
    Node sent = MessageGraphs.sending("m", "pedido", "numero", "n")
        .with(NodeField.KEY, "envio").with(NodeField.FIELDS, FIELDS);

    assertEquals(Map.of(), of(sent));
  }
}
