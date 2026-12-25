package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.LOOKUP;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.calling;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class MessageTasksTest {

  private static final Node PUBLISHED = sending("m", "pedido");
  private static final Node BY_PLATFORM = PUBLISHED.with(
      NodeField.OPERATION_REF, OperationRefs.ofMessage("pedido"));
  private static final Node BY_SERVICE = calling("m", NodeKind.SEND_MESSAGE,
      LOOKUP);

  private static Optional<String> sentBy(Node node) {
    return MessageTasks.sentBy(node, OperationGraphs.declarations())
        .map(MessageDeclaration::id);
  }

  @Test
  void theActivityLeadsTheMessageOnlyToAnOperationOutOfThePlatform() {
    assertFalse(MessageTasks.callsOperation(PUBLISHED));
    assertFalse(MessageTasks.callsOperation(BY_PLATFORM));
    assertTrue(MessageTasks.callsOperation(BY_SERVICE));
    assertFalse(MessageTasks.callsOperation(
        calling("a", NodeKind.AUTOMATED_TASK, LOOKUP)));
  }

  @Test
  void thePlatformPublishesTheMessageWithoutAServiceOperation() {
    Node both = BY_SERVICE.with(NodeField.MESSAGE_REF, "pedido");

    assertTrue(MessageTasks.publishes(PUBLISHED, Semantics.CURRENT));
    assertTrue(MessageTasks.publishes(BY_PLATFORM, Semantics.CURRENT));
    assertFalse(MessageTasks.publishes(both, Semantics.CURRENT));
    assertFalse(MessageTasks.publishes(PUBLISHED, new Semantics(3)));
    assertTrue(ActivityBlocks.runsActivity(both, Semantics.CURRENT));
  }

  @Test
  void theMessageSentIsTheReferredOneOrTheInputOfTheOperation() {
    assertEquals(Optional.of("pedido"), sentBy(PUBLISHED));
    assertEquals(Optional.of("pedido"), sentBy(BY_SERVICE));
    assertEquals(Optional.empty(),
        sentBy(calling("m", NodeKind.SEND_MESSAGE, "nada")));
    assertEquals(Optional.empty(),
        sentBy(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP)));
  }
}
