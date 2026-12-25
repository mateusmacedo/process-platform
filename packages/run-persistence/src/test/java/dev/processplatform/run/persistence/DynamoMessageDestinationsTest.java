package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.RunId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

/**
 * As esperas escolhidas para cada mensagem: só a primeira gravação vale, e as
 * respostas dizem quem falta.
 */
class DynamoMessageDestinationsTest {

  private static final MessageTarget FIRST = new MessageTarget(
      new RunId("r-1"), new ActivationId("token-1"));
  private static final MessageTarget SECOND = new MessageTarget(
      new RunId("r-2.token-4"), new ActivationId("token-9"));
  private static final String FIRST_JSON = "{\"run\":\"r-1\","
      + "\"activation\":\"token-1\"}";
  private static final String SECOND_JSON = "{\"run\":\"r-2.token-4\","
      + "\"activation\":\"token-9\"}";
  private static final String NONE = "[]";
  private static final String UNCHANGED = "pendingWaits = :pending"
      + " AND receivedWaits = :received";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoMessageDestinations destinations = new DynamoMessageDestinations(
      dynamo.client, CONFIG, CLOCK);

  private static Map<String, AttributeValue> stored(String pending,
      String received) {
    return Map.of("pendingWaits", RunTable.text(pending), "receivedWaits",
        RunTable.text(received));
  }

  private static String listed(String... targets) {
    return "[" + String.join(",", targets) + "]";
  }

  private static CompletableFuture<PutItemResponse> written() {
    return CompletableFuture
        .completedFuture(PutItemResponse.builder().build());
  }

  private static <T> CompletableFuture<T> conditionFailed() {
    return CompletableFuture.failedFuture(ConditionalCheckFailedException
        .builder().message("changed").build());
  }

  private void answersThePut(CompletableFuture<PutItemResponse> answer) {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(answer);
  }

  private void answersTheDelete(
      CompletableFuture<DeleteItemResponse> answer) {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(answer);
  }

  private PutItemRequest put() {
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    return sent.getValue();
  }

  private DeleteItemRequest delete() {
    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(dynamo.client).deleteItem(sent.capture());
    return sent.getValue();
  }

  private void writesNothing() {
    verify(dynamo.client, never()).putItem(any(PutItemRequest.class));
    verify(dynamo.client, never()).deleteItem(any(DeleteItemRequest.class));
  }

  private void answered(List<MessageTarget> accepted,
      List<MessageTarget> refused) {
    await(destinations.answered(WORKSPACE, "m-1", accepted, refused));
  }

  @Test
  void theMessageNeverDeliveredHasNoDestination() {
    dynamo.readsNothing();

    assertEquals(Optional.empty(), await(destinations.of(WORKSPACE, "m-1")));
    assertEquals("WS#w-1#MESSAGE#m-1", dynamo.get().key().get("pk").s());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void theDestinationComesBackWithWhoIsMissingAndWhoReceived() {
    dynamo.reads(stored(listed(SECOND_JSON), listed(FIRST_JSON)));

    assertEquals(
        Optional.of(
            new MessageDestination(List.of(SECOND), List.of(FIRST))),
        await(destinations.of(WORKSPACE, "m-1")));
  }

  @Test
  void settlesTheChoiceOnceWithTheExpiryOfTheReceipts() {
    answersThePut(written());

    assertEquals(MessageDestination.to(List.of(FIRST, SECOND)), await(
        destinations.settle(WORKSPACE, "m-1", List.of(FIRST, SECOND))));

    PutItemRequest put = put();
    assertEquals("attribute_not_exists(pk)", put.conditionExpression());
    assertEquals("DESTINATION", put.item().get("sk").s());
    assertEquals(listed(FIRST_JSON, SECOND_JSON),
        put.item().get("pendingWaits").s());
    assertEquals(NONE, put.item().get("receivedWaits").s());
    long expected = MockedDynamo.NOW.plus(Duration.ofDays(30))
        .getEpochSecond();
    assertEquals(Long.toString(expected), put.item().get("expiresAt").n());
  }

  @Test
  void theChoiceSettledBeforeWins() {
    answersThePut(conditionFailed());
    dynamo.reads(stored(listed(SECOND_JSON), NONE));

    assertEquals(MessageDestination.to(List.of(SECOND)),
        await(destinations.settle(WORKSPACE, "m-1", List.of(FIRST))));
  }

  @Test
  void theChoiceThatExpiredBetweenTheTwoCallsIsTheNewOne() {
    answersThePut(conditionFailed());
    dynamo.readsNothing();

    assertEquals(MessageDestination.to(List.of(FIRST)),
        await(destinations.settle(WORKSPACE, "m-1", List.of(FIRST))));
  }

  @Test
  void marksWhoReceivedAndKeepsWhoIsMissingOnlyIfNothingChanged() {
    dynamo.reads(stored(listed(FIRST_JSON, SECOND_JSON), NONE));
    answersThePut(written());

    answered(List.of(FIRST), List.of());

    PutItemRequest put = put();
    assertEquals(listed(SECOND_JSON), put.item().get("pendingWaits").s());
    assertEquals(listed(FIRST_JSON), put.item().get("receivedWaits").s());
    assertEquals(UNCHANGED, put.conditionExpression());
    assertEquals(listed(FIRST_JSON, SECOND_JSON),
        put.expressionAttributeValues().get(":pending").s());
    assertEquals(NONE, put.expressionAttributeValues().get(":received").s());
  }

  @Test
  void whoRefusesLeavesAndWhoReceivedStays() {
    dynamo.reads(stored(listed(FIRST_JSON, SECOND_JSON), NONE));
    answersThePut(written());

    answered(List.of(FIRST), List.of(SECOND));

    assertEquals(NONE, put().item().get("pendingWaits").s());
    assertEquals(listed(FIRST_JSON), put().item().get("receivedWaits").s());
  }

  @Test
  void theChoiceEveryoneRefusedIsUndoneOnlyIfNothingChanged() {
    dynamo.reads(stored(listed(FIRST_JSON), NONE));
    answersTheDelete(CompletableFuture
        .completedFuture(DeleteItemResponse.builder().build()));

    answered(List.of(), List.of(FIRST));

    DeleteItemRequest delete = delete();
    assertEquals("WS#w-1#MESSAGE#m-1", delete.key().get("pk").s());
    assertEquals(UNCHANGED, delete.conditionExpression());
    assertEquals(listed(FIRST_JSON),
        delete.expressionAttributeValues().get(":pending").s());
  }

  @Test
  void theRefusalOfAWaitThatIsNoLongerChosenWritesNothing() {
    dynamo.reads(stored(listed(SECOND_JSON), NONE));

    answered(List.of(), List.of(FIRST));

    writesNothing();
  }

  @Test
  void theWriteThatLosesTheRaceReadsAgainBeforeWriting() {
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(GetItemResponse
            .builder().item(stored(listed(FIRST_JSON, SECOND_JSON), NONE))
            .build()))
        .thenReturn(CompletableFuture.completedFuture(GetItemResponse
            .builder()
            .item(stored(listed(FIRST_JSON), listed(SECOND_JSON))).build()));
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(conditionFailed()).thenReturn(written());

    answered(List.of(FIRST), List.of());

    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client, times(2)).putItem(sent.capture());
    assertEquals(NONE, sent.getValue().item().get("pendingWaits").s());
    assertEquals(listed(SECOND_JSON, FIRST_JSON),
        sent.getValue().item().get("receivedWaits").s());
  }

  @Test
  void theRaceLostEveryTimeGoesUpForTheQueueToDeliverAgain() {
    dynamo.reads(stored(listed(FIRST_JSON), NONE));
    answersThePut(conditionFailed());
    Uni<Void> marked = destinations.answered(WORKSPACE, "m-1",
        List.of(FIRST), List.of());

    assertThrows(ConditionalCheckFailedException.class, () -> await(marked));

    verify(dynamo.client, times(4)).putItem(any(PutItemRequest.class));
  }

  @Test
  void whoReceivedIsMarkedEvenIfTheChoiceExpired() {
    dynamo.readsNothing();
    answersThePut(written());

    answered(List.of(FIRST), List.of());

    PutItemRequest put = put();
    assertEquals("attribute_not_exists(pk)", put.conditionExpression());
    assertEquals(listed(FIRST_JSON), put.item().get("receivedWaits").s());
  }

  @Test
  void anotherFailureGoesUpForTheQueueToDeliverAgain() {
    answersThePut(CompletableFuture
        .failedFuture(new IllegalStateException("fora do ar")));
    Uni<MessageDestination> settled = destinations.settle(WORKSPACE, "m-1",
        List.of(FIRST));

    assertThrows(IllegalStateException.class, () -> await(settled));
  }
}
