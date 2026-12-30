package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Objects;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.support.MovingClock;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionCheck;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

class DynamoClosedWorkspaceTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoSuggestions suggestions = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));
  private final DynamoSettings settings = new DynamoSettings(dynamo.client,
      new TableName("assistance"));
  private final Suggestion pending = new Scenario().pending();

  @Test
  void createsTheSuggestionOnlyWhileTheWorkspaceIsOpen() {
    dynamo.writes();

    awaitResult(suggestions.create(pending));

    assertRequiresTheOpenWorkspace();
  }

  @Test
  void savesTheSettingsOnlyWhileTheWorkspaceIsOpen() {
    dynamo.writes();

    awaitResult(saveEnabled());

    assertRequiresTheOpenWorkspace();
  }

  @Test
  void refusesTheSuggestionOfADeletedWorkspace() {
    dynamo.writes();
    dynamo.refusesInTransaction(write -> write.conditionCheck() != null);

    assertRefused(suggestions.create(pending));
  }

  @Test
  void refusesTheSettingsOfADeletedWorkspace() {
    dynamo.writes();
    dynamo.refusesInTransaction(write -> write.conditionCheck() != null);

    assertRefused(saveEnabled());
  }

  private Uni<Void> saveEnabled() {
    AssistanceSettings enabled = Scenario.enabled(Scenario.WORKSPACE);
    ReceiptScope scope = new ReceiptScope("w-1#p-1",
        new IdempotencyKey("put-1"));
    return settings.save(enabled, new NewReceipt(scope, "hash-1", enabled));
  }

  private void assertRequiresTheOpenWorkspace() {
    ConditionCheck check = dynamo.transaction().transactItems().stream()
        .map(write -> write.conditionCheck()).filter(Objects::nonNull)
        .findFirst().orElseThrow();

    assertEquals(key("WS#w-1#CLOSED", "CLOSED"), check.key());
    assertTrue(
        check.conditionExpression().contains("attribute_not_exists"));
    assertEquals("assistance", check.tableName());
    assertEquals("WS#w-1", dynamo.written().item().get("pk").s());
    verify(dynamo.client, never()).putItem(any(PutItemRequest.class));
  }

  private static Map<String, AttributeValue> key(String partition,
      String sort) {
    return Map.of("pk", AssistanceTable.text(partition), "sk",
        AssistanceTable.text(sort));
  }

  private static void assertRefused(Uni<?> write) {
    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> awaitResult(write));

    assertEquals("WORKSPACE_DELETED", refused.code().name());
  }
}
