package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.LOOKUP;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.ORDERS;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.calling;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.defining;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.OperationRefs;

class OperationInUseTest {

  private static List<OperationInUse> of(Node... middle) {
    return OperationInUse.of(sequence(middle)
        .withDeclarations(OperationGraphs.declarations()));
  }

  private static OperationInUse embedded(String nodeId, String interfaceRef,
      String operationRef) {
    return new OperationInUse(List.of(), nodeId, null, interfaceRef,
        operationRef, false);
  }

  @Test
  void saysTheEmbeddedOperationOfABlockWithoutAChoice() {
    assertEquals(
        List.of(
            embedded("a", OperationRefs.CATALOG_INTERFACE, "http.request.v1"),
            embedded("m", OperationRefs.PLATFORM_INTERFACE,
                "platform.message.pedido.v1"),
            embedded("r", OperationRefs.PLATFORM_INTERFACE,
                "platform.message.pago.v1")),
        of(request("a"), sending("m", "pedido"), receiving("r", "pago"),
            node("t", NodeKind.TASK)));
  }

  @Test
  void saysTheChosenOperationWithTheInterfaceThatDeclaresIt() {
    assertEquals(
        List.of(new OperationInUse(List.of(), "a", null, ORDERS, LOOKUP,
            true)),
        of(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP),
            calling("b", NodeKind.AUTOMATED_TASK, "nada")));
  }

  @Test
  void saysTheOperationOfEachMessageDefinitionOfAnEvent() {
    Node waiting = node("w", NodeKind.WAIT_EVENT).with(
        NodeField.EVENT_DEFINITIONS,
        List.of(defining("d1", "pago", LOOKUP), defining("d2", "pago", null),
            defining("d3", null, null),
            EventDefinition.SignalDefinition.of("d4", "s")));

    assertEquals(
        List.of(
            new OperationInUse(List.of(), "w", "d1", ORDERS, LOOKUP, true),
            new OperationInUse(List.of(), "w", "d2",
                OperationRefs.PLATFORM_INTERFACE, "platform.message.pago.v1",
                false)),
        of(waiting));
  }

  @Test
  void findsTheOperationsInsideTheSubprocesses() {
    Graph inner = sequence(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP));
    Graph middle = sequence(node("deep", NodeKind.SUBPROCESS)
        .with(NodeField.PROCESS, inner));

    assertEquals(
        List.of(new OperationInUse(List.of("sub", "deep"), "a", null, ORDERS,
            LOOKUP, true)),
        of(node("sub", NodeKind.SUBPROCESS).with(NodeField.PROCESS, middle)));
  }
}
