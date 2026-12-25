package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/** As mensagens guardadas na tabela: guardar, ler, apagar e vencer. */
class DynamoRetainedMessagesTest {

  private static final Instant EXPIRY = NOW.plus(Duration.ofHours(24));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoRetainedMessages retained = new DynamoRetainedMessages(
      dynamo.client, CONFIG);

  private static RetainedMessage message(String id, Instant arrivedAt,
      Optional<RunId> source) {
    return new RetainedMessage(WORKSPACE, "pagamento", id, "evt-" + id,
        source, Map.of("numero", 7.0, "itens", List.of("a", "b")), arrivedAt,
        EXPIRY);
  }

  private static ConditionalCheckFailedException refused() {
    return ConditionalCheckFailedException.builder().message("condição")
        .build();
  }

  private void answersThePut(CompletableFuture<PutItemResponse> answer) {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(answer);
  }

  private void answersTheDelete(CompletableFuture<DeleteItemResponse> answer) {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(answer);
  }

  @SafeVarargs
  private void answersTheQuery(Map<String, AttributeValue>... items) {
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            QueryResponse.builder().items(items).build()));
  }

  private Map<String, AttributeValue> writtenBy(RetainedMessage message) {
    answersThePut(CompletableFuture
        .completedFuture(PutItemResponse.builder().build()));
    assertEquals(message, await(retained.hold(message)));
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    assertEquals("attribute_not_exists(pk)",
        sent.getValue().conditionExpression());
    return sent.getValue().item();
  }

  private Map<String, AttributeValue> itemOf(RetainedMessage message) {
    MockedDynamo other = new MockedDynamo();
    when(other.client.putItem(any(PutItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(PutItemResponse.builder().build()));
    await(new DynamoRetainedMessages(other.client, CONFIG).hold(message));
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(other.client).putItem(sent.capture());
    return sent.getValue().item();
  }

  @Test
  void holdsTheMessageOnceUnderItsNameOrderedByTheExpiry() {
    Map<String, AttributeValue> item = writtenBy(
        message("m-1", NOW, Optional.of(new RunId("r-9"))));

    assertEquals("WS#w-1#RETAINED#pagamento", item.get("pk").s());
    assertEquals("m-1", item.get("sk").s());
    assertEquals("MESSAGES#RETAINED", item.get("gsi4pk").s());
    assertEquals("2026-12-11T12:00:00.000000000Z", item.get("gsi4sk").s());
    assertEquals("r-9", item.get("sourceRunId").s());
  }

  @Test
  void theTableOnlyExpiresTheItemAfterTheRoundHadTimeToRecordIt() {
    Map<String, AttributeValue> item = writtenBy(
        message("m-1", NOW, Optional.empty()));

    long safety = EXPIRY.plus(Duration.ofDays(7)).getEpochSecond();
    assertEquals(Long.toString(safety), item.get("expiresAt").n());
    assertFalse(item.containsKey("sourceRunId"));
  }

  @Test
  void theMessageHeldBeforeIsTheOneThatCounts() {
    RetainedMessage before = message("m-1", NOW.minusSeconds(60),
        Optional.empty());
    answersThePut(CompletableFuture.failedFuture(refused()));
    dynamo.reads(itemOf(before));

    assertEquals(before,
        await(retained.hold(message("m-1", NOW, Optional.empty()))));
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void theMessageRemovedBetweenTheTwoCallsIsTheNewOne() {
    RetainedMessage now = message("m-1", NOW, Optional.empty());
    answersThePut(CompletableFuture.failedFuture(refused()));
    dynamo.readsNothing();

    assertEquals(now, await(retained.hold(now)));
  }

  @Test
  void readsTheMessagesOfTheNameByTheOrderOfArrival() {
    RetainedMessage newer = message("a", NOW, Optional.of(new RunId("r-9")));
    RetainedMessage older = message("b", NOW.minusSeconds(1),
        Optional.empty());
    answersTheQuery(itemOf(newer), itemOf(older));

    assertEquals(List.of(older, newer),
        await(retained.named(WORKSPACE, "pagamento")));
  }

  @Test
  void saysWhetherThisCallRemovedTheMessage() {
    answersTheDelete(CompletableFuture
        .completedFuture(DeleteItemResponse.builder().build()));
    assertTrue(await(retained.remove(WORKSPACE, "pagamento", "m-1")));

    answersTheDelete(CompletableFuture.failedFuture(refused()));
    assertFalse(await(retained.remove(WORKSPACE, "pagamento", "m-1")));
  }

  @Test
  void readsTheOnesThatExpiredFromTheIndexUpToTheLimitOfARound() {
    RetainedMessage expired = message("m-1", NOW, Optional.empty());
    answersTheQuery(itemOf(expired));

    assertEquals(List.of(expired), await(retained.expired(EXPIRY)));

    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(dynamo.client).query(sent.capture());
    QueryRequest query = sent.getValue();
    assertEquals("gsi4", query.indexName());
    assertEquals("gsi4pk = :pk AND gsi4sk <= :now",
        query.keyConditionExpression());
    assertEquals("2026-12-11T12:00:00.000000000Z",
        query.expressionAttributeValues().get(":now").s());
    assertEquals(DynamoRetainedMessages.ROUND_LIMIT, query.limit());
  }
}
