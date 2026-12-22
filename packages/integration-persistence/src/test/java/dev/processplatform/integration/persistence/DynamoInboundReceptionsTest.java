package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.ReceptionPage;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

class DynamoInboundReceptionsTest {

  private static final IntegrationId INTEGRATION = new IntegrationId("int-1");
  private static final String PARTITION = "WS#" + WORKSPACE.value()
      + "#IN#int-1";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoInboundReceptions adapter = new DynamoInboundReceptions(
      dynamo.client, new TableName("integ"));
  private final InboundReception accepted = new InboundReception(NOW,
      "sender-key", InboundReception.Outcome.ACCEPTED, null);

  @Test
  void recordWritesTheReceptionUnderTheIntegrationPartition() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));

    adapter.save(WORKSPACE, INTEGRATION, accepted).await().indefinitely();

    ArgumentCaptor<PutItemRequest> captor = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(captor.capture());
    Map<String, AttributeValue> item = captor.getValue().item();
    assertEquals(PARTITION, item.get("pk").s());
    assertEquals("REC#" + String.format("%013d", NOW.toEpochMilli()),
        item.get("sk").s().substring(0, 17));
  }

  @Test
  void recordSetsTheSevenDayTimeToLive() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));

    adapter.save(WORKSPACE, INTEGRATION, accepted).await().indefinitely();

    ArgumentCaptor<PutItemRequest> captor = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(captor.capture());
    long expected = NOW.plus(Duration.ofDays(7)).getEpochSecond();
    assertEquals(String.valueOf(expected),
        captor.getValue().item().get("expiresAt").n());
  }

  @Test
  void latestReturnsTheReceptionsAndTheCursorOfTheNextPage() {
    Map<String, AttributeValue> last = IntegrationTable.key(PARTITION,
        IntegrationTable.receptionSort(NOW, "older"));
    dynamo.query(List.of(InboundItems.reception(PARTITION,
        IntegrationTable.receptionSort(NOW, "newer"), accepted)), last);

    ReceptionPage page = adapter.latest(WORKSPACE, INTEGRATION, 1, null)
        .await().indefinitely();

    assertEquals(List.of(accepted), page.items());
    assertNotNull(page.nextCursor());
  }

  @Test
  void latestReturnsNoCursorOnTheLastPage() {
    dynamo.query(List.of(InboundItems.reception(PARTITION,
        IntegrationTable.receptionSort(NOW, "only"), accepted)), null);

    ReceptionPage page = adapter.latest(WORKSPACE, INTEGRATION, 10, "")
        .await().indefinitely();

    assertNull(page.nextCursor());
  }

  @Test
  void latestTreatsAnEmptyLastKeyAsTheLastPage() {
    dynamo.query(List.of(InboundItems.reception(PARTITION,
        IntegrationTable.receptionSort(NOW, "only"), accepted)), Map.of());

    ReceptionPage page = adapter.latest(WORKSPACE, INTEGRATION, 10, null)
        .await().indefinitely();

    assertNull(page.nextCursor());
  }

  @Test
  void latestReadsNewestFirstWithTheLimit() {
    dynamo.query(List.of(), null);

    adapter.latest(WORKSPACE, INTEGRATION, 5, null).await().indefinitely();

    ArgumentCaptor<QueryRequest> captor = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(captor.capture());
    assertEquals(Boolean.FALSE, captor.getValue().scanIndexForward());
    assertEquals(5, captor.getValue().limit());
  }

  @Test
  void latestRefusesACursorOfAnotherIntegration() {
    String foreign = WebhookCursors.encode(IntegrationTable.key(
        "WS#w-1#IN#other", IntegrationTable.receptionSort(NOW, "x")));

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> adapter.latest(WORKSPACE, INTEGRATION, 10, foreign)
            .await().indefinitely());

    assertEquals(IntegrationError.Code.INVALID_INPUT, error.code());
  }
}
