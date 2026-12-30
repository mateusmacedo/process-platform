package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;

class DynamoWorkspaceClosuresTest {

  private static final WorkspaceClosure CLOSURE = new WorkspaceClosure(
      Scenario.WORKSPACE, "e-1", Scenario.NOW);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWorkspaceClosures closures = new DynamoWorkspaceClosures(
      dynamo.client, new TableName("assistance"));

  @Test
  void marksTheWorkspaceOnceWithoutAnExpiry() {
    dynamo.writes();

    awaitResult(closures.markClosed(CLOSURE));

    Map<?, ?> item = dynamo.put().item();
    assertEquals("WS#w-1#CLOSED", dynamo.put().item().get("pk").s());
    assertEquals("CLOSED", dynamo.put().item().get("sk").s());
    assertEquals("e-1", dynamo.put().item().get("eventId").s());
    assertFalse(item.containsKey("expiresAt"));
    assertEquals("attribute_not_exists(pk)",
        dynamo.put().conditionExpression());
  }

  @Test
  void keepsTheFirstMarkWhenTheDeliveryRepeats() {
    dynamo.refusesTheCondition();

    assertDoesNotThrow(() -> awaitResult(closures.markClosed(CLOSURE)));
  }

  @Test
  void saysThatTheMarkedWorkspaceIsClosed() {
    dynamo.item(Map.of("pk", AssistanceTable.text("WS#w-1#CLOSED")));

    assertTrue(awaitResult(closures.isClosed(Scenario.WORKSPACE)));
    assertTrue(dynamo.read().consistentRead());
  }

  @Test
  void saysThatAWorkspaceWithoutTheMarkIsOpen() {
    dynamo.noItem();

    assertFalse(awaitResult(closures.isClosed(Scenario.WORKSPACE)));
  }
}
