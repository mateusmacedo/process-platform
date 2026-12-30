package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;

/**
 * NOTE: a transação leva o item da lista na posição 0 e o recibo na 1; o
 * formato do item é livre, e por isso o que foi gravado é conferido relendo.
 */
class DynamoRecentWorkspacesTest {

  private static final PersonId ANA = new PersonId("p-ana");
  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final WorkspaceId OTHER = new WorkspaceId("w-other");
  private static final NewReceipt RECEIPT = new NewReceipt(
      new ReceiptScope("p-ana", new IdempotencyKey("key-1")), "hash-1", null);

  @Test
  void listsNothingForWhoNeverChose() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(Map.of());

    assertEquals(List.of(), await(recents(dynamo).of(ANA)).ids());
  }

  @Test
  void writesTheListInItsOwnItemTogetherWithTheReceipt() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(Map.of());
    dynamo.acceptsWrites();

    await(recents(dynamo).open(ANA, LEGAL, RECEIPT));

    List<TransactWriteItem> sent = dynamo.transaction().transactItems();
    assertEquals(2, sent.size());
    Put list = sent.getFirst().put();
    assertEquals(AttributeValue.fromS("PERSON#p-ana"), list.item().get("pk"));
    assertNotEquals(AttributeValue.fromS(AccessTable.PROFILE),
        list.item().get("sk"));
    assertNotNull(list.conditionExpression());
    assertEquals(AttributeValue.fromS("RECEIPT#p-ana"),
        sent.get(1).put().item().get("pk"));
    assertEquals(List.of(LEGAL), readBack(list.item()));
  }

  @Test
  void readsTheListWithAStrongReadBeforeWritingIt() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(Map.of());
    dynamo.acceptsWrites();

    await(recents(dynamo).open(ANA, LEGAL, RECEIPT));

    assertTrue(dynamo.itemRead().consistentRead());
  }

  @Test
  void addsToTheStoredList() {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(storedAfterOpening(OTHER));
    dynamo.acceptsWrites();

    await(recents(dynamo).open(ANA, LEGAL, RECEIPT));

    Put list = dynamo.transaction().transactItems().getFirst().put();
    assertEquals(List.of(LEGAL, OTHER), readBack(list.item()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"ConditionalCheckFailed", "TransactionConflict"})
  void keepsBothWorkspacesWhenAnotherTabWroteFirst(String code) {
    Map<String, AttributeValue> otherTab = storedAfterOpening(OTHER);
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(Map.of(), otherTab);
    when(dynamo.client
        .transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(canceled(code, "None")),
            CompletableFuture.completedFuture(
                TransactWriteItemsResponse.builder().build()));

    await(recents(dynamo).open(ANA, LEGAL, RECEIPT));

    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo.client, times(2)).transactWriteItems(sent.capture());
    Put second = sent.getValue().transactItems().getFirst().put();
    assertEquals(List.of(LEGAL, OTHER), readBack(second.item()));
  }

  @Test
  void givesUpWithAConflictWhenTheListKeepsChanging() {
    MockedDynamo dynamo = new MockedDynamo();
    Map<String, AttributeValue> stored = storedAfterOpening(OTHER);
    dynamo.reads(stored, stored, stored, stored, stored, stored, stored,
        stored, stored, stored);
    dynamo.refusesWrites(canceled("ConditionalCheckFailed", "None"));

    AccessError refused = assertFails(
        recents(dynamo).open(ANA, LEGAL, RECEIPT));

    assertEquals(AccessError.Code.CONFLICT, refused.code());
    verify(dynamo.client, atMost(10))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @ParameterizedTest
  @ValueSource(strings = {"None", "ConditionalCheckFailed"})
  void readsARefusedReceiptAsAnotherAttemptWithoutTryingAgain(String list) {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(Map.of());
    dynamo.refusesWrites(canceled(list, "ConditionalCheckFailed"));

    var attempt = recents(dynamo).open(ANA, LEGAL, RECEIPT);

    assertThrows(ReceiptContended.class, () -> await(attempt));

    verify(dynamo.client, times(1))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  private static Map<String, AttributeValue> storedAfterOpening(
      WorkspaceId workspace) {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(Map.of());
    dynamo.acceptsWrites();
    await(recents(dynamo).open(ANA, workspace, RECEIPT));
    return dynamo.transaction().transactItems().getFirst().put().item();
  }

  private static List<WorkspaceId> readBack(Map<String, AttributeValue> item) {
    MockedDynamo dynamo = new MockedDynamo();
    dynamo.reads(item);
    return await(recents(dynamo).of(ANA)).ids();
  }

  private static DynamoRecentWorkspaces recents(MockedDynamo dynamo) {
    return new DynamoRecentWorkspaces(dynamo.enhanced, MockedDynamo.CONFIG);
  }
}
