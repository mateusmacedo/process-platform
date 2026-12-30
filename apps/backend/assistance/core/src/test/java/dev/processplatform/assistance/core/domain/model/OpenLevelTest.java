package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class OpenLevelTest {

  private static final Graph PURCHASE = Purchase.graph();
  private static final Graph PROCESS = Graph.of(List.of(
      Node.of("sub", NodeKind.SUBPROCESS, "Compra")
          .with(NodeField.PROCESS, PURCHASE),
      Node.of("tarefa", NodeKind.HUMAN_TASK, "Tarefa")), List.of());

  @Test
  void opensTheProcessItself() {
    assertSame(PROCESS, OpenLevel.of(PROCESS, List.of()));
  }

  @Test
  void opensASubprocess() {
    assertEquals(PURCHASE, OpenLevel.of(PROCESS, List.of("sub")));
  }

  @ParameterizedTest
  @CsvSource({"outro", "tarefa"})
  void refusesALevelThatDoesNotExist(String nodeId) {
    List<String> path = List.of(nodeId);

    assertThrows(AssistanceError.class, () -> OpenLevel.of(PROCESS, path));
  }

  @ParameterizedTest
  @CsvSource({"'', '', ''", "pedido, '', ''", "decisao, alto, ''",
      "pedido, '', campo-valor"})
  void takesASelectionThatExists(String nodeId, String branchId,
      String fieldId) {
    SuggestionSelection selection = new SuggestionSelection(nodeId, branchId,
        fieldId);

    assertDoesNotThrow(
        () -> OpenLevel.requireSelected(PURCHASE, selection));
  }

  @ParameterizedTest
  @CsvSource({"outro, '', ''", "decisao, outro, ''", "pedido, '', outro"})
  void refusesASelectionThatDoesNotExist(String nodeId, String branchId,
      String fieldId) {
    SuggestionSelection selection = new SuggestionSelection(nodeId, branchId,
        fieldId);

    assertThrows(AssistanceError.class,
        () -> OpenLevel.requireSelected(PURCHASE, selection));
  }
}
