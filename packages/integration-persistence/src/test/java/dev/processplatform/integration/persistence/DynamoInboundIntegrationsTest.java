package dev.processplatform.integration.persistence;

import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import org.mockito.ArgumentCaptor;
import java.util.concurrent.CompletableFuture;
import static dev.processplatform.integration.persistence.MockedDynamo.await;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.ArgumentMatchers.any;
import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoInboundIntegrationsTest {

  private static final IntegrationId ID = new IntegrationId("int-1");
  private static final String CLIENT_ID = "client-1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoInboundIntegrations adapter = new DynamoInboundIntegrations(
      dynamo.client, new TableName("integ"));
  private final InboundIntegration integration = InboundIntegration.create(ID,
      WORKSPACE,
      InboundDefinition.of("Fila de pedidos", InboundKind.CREATE_CARD,
          "board-1", "column-1", true),
      CLIENT_ID, ACTOR, NOW);
  private final IdempotencyReceipt receipt = IdempotencyReceipt.of(WORKSPACE,
      ACTOR, KEY, "fingerprint", ID.value(), NOW);

  @Test
  void listsTheIntegrationsOfTheWorkspace() {
    dynamo.query(List.of(InboundItems.integration(integration)), null);

    assertEquals(List.of(integration),
        adapter.listIn(WORKSPACE).await().indefinitely());
  }

  @Test
  void findReturnsTheIntegration() {
    dynamo.item(InboundItems.integration(integration));

    assertEquals(integration,
        adapter.find(WORKSPACE, ID).await().indefinitely());
  }

  @Test
  void findReturnsNullWhenTheIntegrationDoesNotExist() {
    dynamo.noItem();

    assertNull(adapter.find(WORKSPACE, ID).await().indefinitely());
  }

  @Test
  void findByClientIdReturnsTheIntegrationOfTheClient() {
    dynamo.item(InboundItems.integration(integration));
    dynamo.query(List.of(InboundItems.integration(integration)), null);

    assertEquals(integration,
        adapter.findByClientId(CLIENT_ID).await().indefinitely());
  }

  @Test
  void findByClientIdReturnsNullWhenNoIntegrationHasTheClient() {
    dynamo.query(List.of(), null);

    assertNull(adapter.findByClientId(CLIENT_ID).await().indefinitely());
  }

  @Test
  void findByClientIdQueriesTheClientIndex() {
    dynamo.query(List.of(), null);

    adapter.findByClientId(CLIENT_ID).await().indefinitely();

    verify(dynamo.client).query(
        org.mockito.ArgumentMatchers.argThat(
            (QueryRequest request) -> "gsi2".equals(request.indexName())
                && "CLIENT#client-1".equals(request.expressionAttributeValues()
                    .get(":client").s())));
  }

  @Test
  void addCommitsTheIntegrationWithItsReceipt() {
    dynamo.transactionCommitted();

    adapter.add(integration, receipt).await().indefinitely();

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(4, written.size());
    assertOpenWorkspaceGuard(written.get(3));
    assertEquals(IntegrationTable.key("WS#w-1", "COUNT#inbound"),
        written.get(0).update().key());
    assertEquals(InboundItems.integration(integration),
        written.get(1).put().item());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(2).put());
  }

  @Test
  void addRefusesWhenTheWorkspaceReachedTheLimit() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None", "None");

    assertCode(IntegrationError.Code.INBOUND_INTEGRATION_LIMIT_REACHED,
        () -> adapter.add(integration, receipt).await().indefinitely());
  }

  @Test
  void addRefusesAKeyReusedForAnotherRequest() {
    dynamo.transactionCanceled("None", "None", MockedDynamo.CONDITION_FAILED);

    assertCode(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED,
        () -> adapter.add(integration, receipt).await().indefinitely());
  }

  @Test
  void changeCommitsTheDefinitionWhenTheRevisionMatches() {
    dynamo.transactionCommitted();

    adapter.change(integration, 1, receipt).await().indefinitely();

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(3, written.size());
    assertOpenWorkspaceGuard(written.get(2));
    assertEquals(InboundItems.integration(integration),
        written.get(0).put().item());
    assertEquals("1", written.get(0).put().expressionAttributeValues()
        .get(":expected").n());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(1).put());
  }

  @Test
  void changeRefusesAStaleRevision() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None");

    assertCode(IntegrationError.Code.PRECONDITION_FAILED,
        () -> adapter.change(integration, 1, receipt).await().indefinitely());
  }

  @Test
  void markRemovalSetsTheFlagWhenTheRevisionMatches() {
    dynamo.updateCommitted();

    adapter.markRemoval(integration, 1).await().indefinitely();

    UpdateItemRequest written = dynamo.updated();
    assertEquals(IntegrationTable.key("WS#w-1",
        IntegrationTable.inboundSort(integration.id())), written.key());
    assertEquals("1", written.expressionAttributeValues().get(":expected").n());
    assertTrue(written.expressionAttributeValues().get(":marked").bool());
  }

  @Test
  void markRemovalRefusesAStaleRevision() {
    dynamo.updateConditionFailed();

    assertCode(IntegrationError.Code.PRECONDITION_FAILED,
        () -> adapter.markRemoval(integration, 1).await().indefinitely());
  }

  @Test
  void removeDeletesTheMarkedIntegration() {
    dynamo.transactionCommitted();

    adapter.remove(integration, receipt).await().indefinitely();

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(3, written.size());
    assertEquals(
        IntegrationTable.key("WS#w-1",
            IntegrationTable.inboundSort(integration.id())),
        written.get(0).delete().key());
    assertEquals(IntegrationTable.key("WS#w-1", "COUNT#inbound"),
        written.get(1).update().key());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(2).put());
  }

  @Test
  void removeRefusesAnIntegrationNotMarkedForRemoval() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None", "None");

    assertCode(IntegrationError.Code.NOT_FOUND,
        () -> adapter.remove(integration, receipt).await().indefinitely());
  }

  @Test
  void keepsTheClientIndexKeysInTheItemWrittenByAdd() {
    Map<String, AttributeValue> item = InboundItems.integration(integration);

    assertEquals("CLIENT#client-1", item.get("gsi2pk").s());
    assertEquals("WS#" + WORKSPACE.value() + "#IN#int-1",
        item.get("gsi2sk").s());
  }

  @Test
  void findByClientIdReturnsNullWhenTheReadItemIsGone() {
    dynamo.query(List.of(InboundItems.integration(integration)), null);
    dynamo.noItem();

    assertNull(adapter.findByClientId(CLIENT_ID).await().indefinitely());
  }

  @Test
  void findByClientIdReturnsNullWhenTheReadItemHasAnotherClient() {
    InboundIntegration rotated = InboundIntegration.create(ID, WORKSPACE,
        integration.definition(), "client-rotated", ACTOR, NOW);
    dynamo.query(List.of(InboundItems.integration(integration)), null);
    dynamo.item(InboundItems.integration(rotated));

    assertNull(adapter.findByClientId(CLIENT_ID).await().indefinitely());
  }

  @Test
  void findByClientIdReturnsTheMarkedIntegrationSoItRefusesMessages() {
    InboundIntegration marked = integration.markedForRemoval();
    dynamo.query(List.of(InboundItems.integration(integration)), null);
    dynamo.item(InboundItems.integration(marked));

    InboundIntegration found = adapter.findByClientId(CLIENT_ID)
        .await().indefinitely();

    assertEquals(true, found.removalPending());
    assertEquals(false, found.acceptsMessages());
  }

  @Test
  void findByClientIdReturnsTheDisabledIntegrationSoItRefusesMessages() {
    InboundIntegration disabled = InboundIntegration.create(ID, WORKSPACE,
        InboundDefinition.of("Fila", InboundKind.SIGNAL_RUN, null, null, false),
        CLIENT_ID, ACTOR, NOW);
    dynamo.query(List.of(InboundItems.integration(integration)), null);
    dynamo.item(InboundItems.integration(disabled));

    InboundIntegration found = adapter.findByClientId(CLIENT_ID)
        .await().indefinitely();

    assertEquals(false, found.acceptsMessages());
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

    var pending = adapter.add(integration, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> await(pending));

    assertEquals(IntegrationError.Code.WORKSPACE_DELETED, error.code());
  }

  @Test
  void changeOfADeletedWorkspaceIsRefusedBeforeAnyOtherRefusal() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None",
        MockedDynamo.CONDITION_FAILED);

    var pending = adapter.change(integration, 1, receipt);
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

    adapter.add(integration, receipt).await().indefinitely();

    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void givesUpAfterThreeRepeatsOfAConflict() {
    dynamo.transactionCanceled("None", "None", "None", "TransactionConflict");

    var pending = adapter.add(integration, receipt);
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

  private static void assertCode(IntegrationError.Code expected,
      Runnable call) {
    IntegrationError error = assertThrows(IntegrationError.class, call::run);
    assertEquals(expected, error.code());
  }
}
