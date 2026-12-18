package dev.playground.integration.persistence;

import static dev.playground.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static dev.playground.integration.persistence.TestAwait.awaitResult;

import dev.playground.integration.core.domain.model.DeliveryId;
import dev.playground.integration.core.domain.model.DeliveryState;
import dev.playground.integration.core.domain.model.WebhookDelivery;
import dev.playground.integration.core.domain.model.WebhookEvent;
import dev.playground.integration.core.domain.model.WebhookId;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

class DynamoWebhookDeliveryWritesTest {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoWebhookDeliveries adapter = new DynamoWebhookDeliveries(
      dynamo.client, new TableName("integ"));
  private final WebhookDelivery pending = WebhookDelivery.pending(
      new DeliveryId("1-dlv"), WORKSPACE, WEBHOOK, "evt-1",
      WebhookEvent.CARD_MOVED, NOW, "{}", NOW);

  @Test
  void createsTheDeliveryWhenItsKeyIsFree() {
    accept(PutItemResponse.builder().build());

    assertTrue(adapter.createIfAbsent(pending).await().indefinitely());

    assertEquals("attribute_not_exists(pk)", lastPut().conditionExpression());
  }

  @Test
  void reportsAnAlreadyStoredDeliveryWithoutFailing() {
    refuse();

    assertFalse(adapter.createIfAbsent(pending).await().indefinitely());
  }

  @Test
  void replacesTheDeliveryOnlyWhenItIsStillTheExpectedVersion() {
    accept(PutItemResponse.builder().build());
    WebhookDelivery claimed = pending.claimed(NOW.plusSeconds(300));

    assertTrue(adapter.replace(pending, claimed).await().indefinitely());

    PutItemRequest request = lastPut();
    assertTrue(request.conditionExpression().contains("#attempts = :attempts"));
    assertEquals("0", request.expressionAttributeValues().get(":attempts").n());
    assertEquals("pending", request.expressionAttributeValues()
        .get(":state").s());
    assertEquals("in_progress", request.item().get("state").s());
  }

  @Test
  void reportsAReplacedVersionWithoutOverwritingIt() {
    refuse();

    assertFalse(adapter.replace(pending, pending.claimed(NOW.plusSeconds(300)))
        .await().indefinitely());
  }

  @Test
  void failsOnAnyWriteErrorThatIsNotAConditionalRefusal() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("rede")));

    var outcome = adapter.createIfAbsent(pending);
    assertThrows(RuntimeException.class, () -> awaitResult(outcome));
  }

  @Test
  void readsTheDueDeliveriesFromTheScheduleIndex() {
    dynamo.query(List.of(WebhookItems.delivery(pending)), null);

    List<WebhookDelivery> due = adapter.due(NOW, 50).await().indefinitely();

    assertEquals(List.of(pending), due);
    QueryRequest query = lastQuery();
    assertEquals("gsi1", query.indexName());
    assertEquals(50, query.limit().intValue());
    assertEquals("DELIVERY", query.expressionAttributeValues()
        .get(":partition").s());
  }

  @Test
  void readsNoDeliveryWhenNothingIsDue() {
    dynamo.query(List.of(), null);

    assertTrue(adapter.due(NOW, 50).await().indefinitely().isEmpty());
  }

  private void accept(PutItemResponse response) {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(response));
  }

  private void refuse() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(ConditionalCheckFailedException.builder()
            .message("condição").build()));
  }

  private PutItemRequest lastPut() {
    ArgumentCaptor<PutItemRequest> captor = ArgumentCaptor.forClass(
        PutItemRequest.class);
    verify(dynamo.client).putItem(captor.capture());
    return captor.getValue();
  }

  private QueryRequest lastQuery() {
    ArgumentCaptor<QueryRequest> captor = ArgumentCaptor.forClass(
        QueryRequest.class);
    verify(dynamo.client).query(captor.capture());
    return captor.getValue();
  }

}
