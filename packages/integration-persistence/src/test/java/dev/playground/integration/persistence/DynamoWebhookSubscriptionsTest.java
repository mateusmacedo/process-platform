package dev.playground.integration.persistence;

import static dev.playground.integration.core.application.service.Scenario.ACTOR;
import static dev.playground.integration.core.application.service.Scenario.KEY;
import static dev.playground.integration.core.application.service.Scenario.NOW;
import static dev.playground.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import dev.playground.integration.core.IntegrationError;
import dev.playground.integration.core.application.service.Scenario;
import dev.playground.integration.core.domain.model.IdempotencyReceipt;
import dev.playground.integration.core.domain.model.WebhookId;
import dev.playground.integration.core.domain.model.WebhookSubscription;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoWebhookSubscriptionsTest {

  private static final WebhookId ID = new WebhookId("sub-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWebhookSubscriptions adapter = new DynamoWebhookSubscriptions(
      dynamo.client, new TableName("integ"));
  private final WebhookSubscription subscription = Scenario.subscription(ID, 1);
  private final IdempotencyReceipt receipt = IdempotencyReceipt.of(WORKSPACE,
      ACTOR, KEY, "fingerprint", "sub-1", NOW);

  @Test
  void listsEveryPageOfTheWorkspace() {
    Map<String, AttributeValue> lastKey = IntegrationTable.key("WS#w-1",
        "SUB#sub-1");
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(WebhookItems.subscription(subscription)))
            .lastEvaluatedKey(lastKey).build()))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(WebhookItems.subscription(subscription)))
            .build()));

    List<WebhookSubscription> listed = adapter.listIn(WORKSPACE)
        .await().indefinitely();

    assertEquals(2, listed.size());
    assertEquals(subscription, listed.get(0));
  }

  @Test
  void findReturnsTheSubscriptionOrNull() {
    dynamo.item(WebhookItems.subscription(subscription));
    assertEquals(subscription, adapter.find(WORKSPACE, ID)
        .await().indefinitely());

    dynamo.noItem();
    assertNull(adapter.find(WORKSPACE, ID).await().indefinitely());
  }

  @Test
  void addCommitsTheSubscriptionAndItsReceipt() {
    dynamo.transactionCommitted();

    adapter.add(subscription, receipt).await().indefinitely();
  }

  @Test
  void addRefusesAtTheLimitByTheCounterPosition() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None", "None");

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.add(subscription, receipt).await().indefinitely());

    assertEquals(IntegrationError.Code.WEBHOOK_LIMIT_REACHED, error.code());
  }

  @Test
  void addRefusesAReceiptAlreadyWrittenByTheSameKey() {
    dynamo.transactionCanceled("None", "None", MockedDynamo.CONDITION_FAILED);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.add(subscription, receipt).await().indefinitely());

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void anUnmappedCancellationStaysAsItIs() {
    dynamo.transactionCanceled("None", MockedDynamo.CONDITION_FAILED, "None");

    assertThrows(TransactionCanceledException.class,
        () -> adapter.add(subscription, receipt).await().indefinitely());
  }

  @Test
  void changeCommitsTheNewRevision() {
    dynamo.transactionCommitted();

    adapter.change(subscription, 1, receipt).await().indefinitely();
  }

  @Test
  void changeWithAStaleRevisionIsPreconditionFailed() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None");

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.change(subscription, 1, receipt).await().indefinitely());

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void changeWithAReusedKeyIsRefused() {
    dynamo.transactionCanceled("None", MockedDynamo.CONDITION_FAILED);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.change(subscription, 1, receipt).await().indefinitely());

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void markRemovalCommitsWhileTheRevisionHolds() {
    dynamo.updateCommitted();

    adapter.markRemoval(subscription.markedForRemoval(), 1)
        .await().indefinitely();
  }

  @Test
  void markRemovalWithAStaleRevisionIsPreconditionFailed() {
    dynamo.updateConditionFailed();

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.markRemoval(subscription.markedForRemoval(), 9)
            .await().indefinitely());

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void removeCommitsTheDeleteAndTheCounter() {
    dynamo.transactionCommitted();

    adapter.remove(subscription.markedForRemoval(), receipt)
        .await().indefinitely();
  }

  @Test
  void removeOfAnAlreadyRemovedSubscriptionIsNotFound() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None", "None");

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.remove(subscription.markedForRemoval(), receipt)
            .await().indefinitely());

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void removeWithAReusedKeyIsRefused() {
    dynamo.transactionCanceled("None", "None", MockedDynamo.CONDITION_FAILED);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.remove(subscription.markedForRemoval(), receipt)
            .await().indefinitely());

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }
}
