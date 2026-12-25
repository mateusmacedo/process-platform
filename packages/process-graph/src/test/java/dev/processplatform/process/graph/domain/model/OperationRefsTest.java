package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.LOOKUP;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.calling;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.defining;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.OperationRefs.Origin;

class OperationRefsTest {

  @Test
  void theIdSaysWhereTheOperationComesFrom() {
    assertEquals(Origin.DECLARED, OperationRefs.originOf(LOOKUP));
    assertEquals(Origin.CATALOG, OperationRefs.originOf("http.request.v1"));
    assertEquals(Origin.PLATFORM,
        OperationRefs.originOf("platform.message.pedido.v1"));
  }

  @Test
  void theFormOfTheEmbeddedOnesIsReserved() {
    assertTrue(OperationRefs.isReserved(OperationRefs.CATALOG_INTERFACE));
    assertTrue(OperationRefs.isReserved(OperationRefs.PLATFORM_INTERFACE));
    assertTrue(OperationRefs.isReserved("http.request.v1"));
    assertTrue(OperationRefs.isReserved("platform.message.pedido.v1"));
    assertFalse(OperationRefs.isReserved(LOOKUP));
  }

  @Test
  void readsTheMessageOfAnOperationOfThePlatform() {
    assertEquals(Optional.of("a.b"),
        OperationRefs.messageOf(OperationRefs.ofMessage("a.b")));
    assertEquals(Optional.empty(),
        OperationRefs.messageOf("platform.message.pedido"));
    assertEquals(Optional.empty(),
        OperationRefs.messageOf("platform.message.v1"));
    assertEquals(Optional.empty(), OperationRefs.messageOf("http.request.v1"));
  }

  @Test
  void onlyTheKindsThatCallAnOperationChooseOne() {
    Node blank = request("a").with(NodeField.OPERATION_REF, " ");
    Node task = node("t", NodeKind.TASK).with(NodeField.OPERATION_REF, LOOKUP);
    Node declared = calling("a", NodeKind.AUTOMATED_TASK, LOOKUP);
    Node embedded = calling("a", NodeKind.AUTOMATED_TASK, "http.request.v1");

    assertEquals(Optional.empty(), OperationRefs.chosenBy(blank));
    assertEquals(Optional.empty(), OperationRefs.chosenBy(task));
    assertEquals(Optional.of(LOOKUP), OperationRefs.chosenBy(declared));
    assertEquals(Optional.of(LOOKUP), OperationRefs.declaredBy(declared));
    assertEquals(Optional.empty(), OperationRefs.declaredBy(embedded));
  }

  @Test
  void theChosenOperationIsTheOneInForceInTheNode() {
    assertEquals(Optional.of(LOOKUP), OperationRefs
        .inForce(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP)));
    assertEquals(Optional.of(LOOKUP), OperationRefs.inForce(
        receiving("r", "pago").with(NodeField.OPERATION_REF, LOOKUP)));
  }

  @Test
  void withoutAChoiceTheEmbeddedOperationIsInForceInTheNode() {
    assertEquals(Optional.of("http.request.v1"),
        OperationRefs.inForce(request("a")));
    assertEquals(Optional.of("platform.message.pedido.v1"),
        OperationRefs.inForce(sending("m", "pedido")));
    assertEquals(Optional.of("platform.message.pago.v1"),
        OperationRefs.inForce(receiving("r", "pago")));
    assertEquals(Optional.empty(),
        OperationRefs.inForce(node("a", NodeKind.AUTOMATED_TASK)));
    assertEquals(Optional.empty(),
        OperationRefs.inForce(node("t", NodeKind.TASK)));
  }

  @Test
  void aMessageDefinitionAlsoHasAnOperationInForce() {
    EventDefinition.MessageDefinition plain = EventDefinition.MessageDefinition
        .of("d", "pedido");

    assertEquals(Optional.of("platform.message.pedido.v1"),
        OperationRefs.inForce(plain));
    assertEquals(Optional.empty(), OperationRefs.chosenBy(plain));
    assertEquals(Optional.of(LOOKUP),
        OperationRefs.inForce(defining("d", "pedido", LOOKUP)));
    assertEquals(Optional.empty(),
        OperationRefs.inForce(defining("d", null, null)));
  }
}
