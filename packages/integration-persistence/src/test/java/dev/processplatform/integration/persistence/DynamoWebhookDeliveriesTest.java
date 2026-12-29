package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static dev.processplatform.integration.persistence.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class DynamoWebhookDeliveriesTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final String PARTITION = "WS#w-1#SUB#sub-1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWebhookDeliveries adapter = new DynamoWebhookDeliveries(
      dynamo.client, new TableName("integ"));
  private final WebhookDelivery pending = WebhookDelivery.pending(
      new DeliveryId("1-dlv"), WORKSPACE, WEBHOOK, "evt-1",
      WebhookEvent.CARD_MOVED, NOW, "{}", NOW);
  private final IdempotencyReceipt receipt = IdempotencyReceipt.of(WORKSPACE,
      ACTOR, KEY, "fingerprint", "1-dlv", NOW);

  @Test
  void aPageWithoutMoreItemsHasNoCursor() {
    dynamo.query(List.of(WebhookItems.delivery(pending)), null);

    DeliveryPage page = adapter.page(WORKSPACE, WEBHOOK, "", 20)
        .await().indefinitely();

    assertEquals(List.of(pending), page.items());
    assertEquals("", page.nextCursor());
  }

  @Test
  void aPageWithMoreItemsReturnsACursorToContinue() {
    Map<String, AttributeValue> last = IntegrationTable.key(PARTITION,
        "DLV#1-dlv");
    dynamo.query(List.of(WebhookItems.delivery(pending)), last);

    DeliveryPage page = adapter.page(WORKSPACE, WEBHOOK, null, 1)
        .await().indefinitely();

    assertFalse(page.nextCursor().isEmpty());
    assertEquals("DLV#1-dlv", WebhookCursors.decode(page.nextCursor(),
        PARTITION).get("sk").s());
  }

  @Test
  void theCursorIsSentAsTheStartOfTheNextPage() {
    String cursor = WebhookCursors.encode(IntegrationTable.key(PARTITION,
        "DLV#1-dlv"));
    dynamo.query(List.of(), null);

    DeliveryPage page = adapter.page(WORKSPACE, WEBHOOK, cursor, 20)
        .await().indefinitely();

    assertTrue(page.items().isEmpty());
  }

  @Test
  void aCursorOfAnotherSubscriptionIsRefusedBeforeReading() {
    String cursor = WebhookCursors.encode(IntegrationTable.key(
        "WS#w-1#SUB#sub-2", "DLV#1-dlv"));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.page(WORKSPACE, WEBHOOK, cursor, 20));

    assertEquals(IntegrationError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void findReturnsTheDeliveryOrNull() {
    dynamo.item(WebhookItems.delivery(pending));
    assertEquals(pending, adapter.find(WORKSPACE, WEBHOOK,
        new DeliveryId("1-dlv")).await().indefinitely());

    dynamo.noItem();
    assertNull(adapter.find(WORKSPACE, WEBHOOK, new DeliveryId("1-dlv"))
        .await().indefinitely());
  }

  @Test
  void rescheduleCommitsTheDeliveryAndTheReceipt() {
    dynamo.transactionCommitted();

    adapter.reschedule(pending, receipt).await().indefinitely();

    List<TransactWriteItem> written = dynamo.transacted();
    assertEquals(2, written.size());
    assertEquals(WebhookItems.delivery(pending), written.get(0).put().item());
    assertEquals(IntegrationTable.receiptPut("integ", receipt),
        written.get(1).put());
  }

  @Test
  void rescheduleOfAnOpenDeliveryIsRefused() {
    dynamo.transactionCanceled(MockedDynamo.CONDITION_FAILED, "None");

    Uni<?> rescheduling = adapter.reschedule(pending, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(rescheduling));

    assertEquals(IntegrationError.Code.DELIVERY_IN_PROGRESS, error.code());
  }

  @Test
  void rescheduleWithAReusedKeyIsRefused() {
    dynamo.transactionCanceled("None", MockedDynamo.CONDITION_FAILED);

    Uni<?> rescheduling = adapter.reschedule(pending, receipt);
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> awaitResult(rescheduling));

    assertEquals(IntegrationError.Code.IDEMPOTENCY_KEY_REUSED, error.code());
  }

  @Test
  void theQueryReadsTheSubscriptionNewestFirstWithTheLimit() {
    dynamo.query(List.of(), null);
    adapter.page(WORKSPACE, WEBHOOK, "", 5).await().indefinitely();

    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor.forClass(
        QueryRequest.class);
    verify(dynamo.client).query(sent.capture());
    assertEquals(PARTITION,
        sent.getValue().expressionAttributeValues().get(":pk").s());
    assertFalse(sent.getValue().scanIndexForward());
    assertEquals(5, sent.getValue().limit().intValue());
  }
}
