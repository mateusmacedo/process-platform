package dev.processplatform.integration.persistence;

import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import org.mockito.ArgumentCaptor;
import static dev.processplatform.integration.persistence.MockedDynamo.await;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.persistence.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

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

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(4, written.size());
    assertOpenWorkspaceGuard(written.get(3));
    assertEquals(IntegrationTable.key("WS#w-1", "COUNT#webhooks"),
        written.get(0).update().key());
    assertEquals(WebhookItems.subscription(subscription),
        written.get(1).put().item());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(2).put());
  }

  @Test
  void addRefusesAtTheLimitByTheCounterPosition() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None", "None");

    var pending = adapter.add(subscription, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.WEBHOOK_LIMIT_REACHED, error.code());
  }

  @Test
  void addRefusesAReceiptAlreadyWrittenByTheSameKey() {
    dynamo.transactionCanceled("None", "None", MockedDynamo.CONDITION_FAILED);

    var pending = adapter.add(subscription, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void anUnmappedCancellationStaysAsItIs() {
    dynamo.transactionCanceled("None", MockedDynamo.CONDITION_FAILED, "None");

    var pending = adapter.add(subscription, receipt);
    assertThrows(TransactionCanceledException.class,
        () -> awaitResult(pending));
  }

  @Test
  void changeCommitsTheNewRevision() {
    dynamo.transactionCommitted();

    adapter.change(subscription, 1, receipt).await().indefinitely();

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(3, written.size());
    assertOpenWorkspaceGuard(written.get(2));
    assertEquals(WebhookItems.subscription(subscription),
        written.get(0).put().item());
    assertEquals("1", written.get(0).put().expressionAttributeValues()
        .get(":expected").n());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(1).put());
  }

  @Test
  void changeWithAStaleRevisionIsPreconditionFailed() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None");

    var pending = adapter.change(subscription, 1, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void changeWithAReusedKeyIsRefused() {
    dynamo.transactionCanceled("None", MockedDynamo.CONDITION_FAILED);

    var pending = adapter.change(subscription, 1, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void markRemovalCommitsWhileTheRevisionHolds() {
    dynamo.updateCommitted();

    adapter.markRemoval(subscription.markedForRemoval(), 1)
        .await().indefinitely();

    UpdateItemRequest written = dynamo.updated();
    assertEquals(
        IntegrationTable.key("WS#w-1",
            IntegrationTable.subscriptionSort(subscription.id())),
        written.key());
    assertEquals("1", written.expressionAttributeValues().get(":expected").n());
    assertTrue(written.expressionAttributeValues().get(":marked").bool());
  }

  @Test
  void markRemovalWithAStaleRevisionIsPreconditionFailed() {
    dynamo.updateConditionFailed();

    var pending = adapter.markRemoval(subscription.markedForRemoval(), 9);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.PRECONDITION_FAILED, error.code());
  }

  @Test
  void removeCommitsTheDeleteAndTheCounter() {
    dynamo.transactionCommitted();

    adapter.remove(subscription.markedForRemoval(), receipt)
        .await().indefinitely();

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(3, written.size());
    assertEquals(
        IntegrationTable.key("WS#w-1",
            IntegrationTable.subscriptionSort(subscription.id())),
        written.get(0).delete().key());
    assertEquals(IntegrationTable.key("WS#w-1", "COUNT#webhooks"),
        written.get(1).update().key());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(2).put());
  }

  @Test
  void removeOfAnAlreadyRemovedSubscriptionIsNotFound() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None", "None");

    var pending = adapter.remove(subscription.markedForRemoval(), receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.NOT_FOUND, error.code());
  }

  @Test
  void removeWithAReusedKeyIsRefused() {
    dynamo.transactionCanceled("None", "None", MockedDynamo.CONDITION_FAILED);

    var pending = adapter.remove(subscription.markedForRemoval(), receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(pending));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  private static void assertOpenWorkspaceGuard(TransactWriteItem guard) {
    assertEquals(IntegrationTable.key("WS#w-1", "CLOSED"),
        guard.conditionCheck().key());
    assertEquals("integ", guard.conditionCheck().tableName());
    assertEquals("attribute_not_exists(pk)",
        guard.conditionCheck().conditionExpression());
  }

  @Test
  void addOfADeletedWorkspaceIsRefusedBeforeAnyOtherRefusal() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None",
        MockedDynamo.CONDITION_FAILED, MockedDynamo.CONDITION_FAILED);

    var pending = adapter.add(subscription, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> await(pending));

    assertEquals(IntegrationError.Code.WORKSPACE_DELETED, error.code());
  }

  @Test
  void changeOfADeletedWorkspaceIsRefusedBeforeAnyOtherRefusal() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None",
        MockedDynamo.CONDITION_FAILED);

    var pending = adapter.change(subscription, 1, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> await(pending));

    assertEquals(IntegrationError.Code.WORKSPACE_DELETED, error.code());
  }

  @Test
  void repeatsTheWriteCanceledByAConflict() {
    when(dynamo.client
        .transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(MockedDynamo
            .canceled("None", "None", "None", "TransactionConflict")))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));

    adapter.add(subscription, receipt).await().indefinitely();

    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void givesUpAfterThreeRepeatsOfAConflict() {
    dynamo.transactionCanceled("None", "None", "None", "TransactionConflict");

    var pending = adapter.add(subscription, receipt);
    assertThrows(TransactionCanceledException.class,
        () -> await(pending));

    verify(dynamo.client, times(4))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void listsTheWorkspaceWithAConsistentRead() {
    dynamo.query(List.of(), null);

    adapter.listIn(WORKSPACE).await().indefinitely();

    ArgumentCaptor<QueryRequest> query = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(query.capture());
    assertTrue(query.getValue().consistentRead());
  }
}
