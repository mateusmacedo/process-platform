package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.RunId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

/** A espera escolhida para cada mensagem: só a primeira gravação vale. */
class DynamoMessageDestinationsTest {

  private static final MessageTarget CHOSEN = new MessageTarget(
      new RunId("r-1"), new ActivationId("token-1"));
  private static final Map<String, AttributeValue> OTHER = Map.of("runId",
      RunTable.text("r-2"), "activationId", RunTable.text("token-9"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoMessageDestinations destinations = new DynamoMessageDestinations(
      dynamo.client, CONFIG, CLOCK);

  private void answersThePut(CompletableFuture<PutItemResponse> answer) {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(answer);
  }

  private static CompletableFuture<PutItemResponse> alreadySettled() {
    return CompletableFuture.failedFuture(ConditionalCheckFailedException
        .builder().message("exists").build());
  }

  @Test
  void theMessageNeverDeliveredHasNoDestination() {
    dynamo.readsNothing();

    assertEquals(Optional.empty(), await(destinations.of(WORKSPACE, "m-1")));
    assertEquals("WS#w-1#MESSAGE#m-1", dynamo.get().key().get("pk").s());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void settlesTheChoiceOnceWithTheExpiryOfTheReceipts() {
    answersThePut(CompletableFuture
        .completedFuture(PutItemResponse.builder().build()));

    assertEquals(CHOSEN,
        await(destinations.settle(WORKSPACE, "m-1", CHOSEN)));

    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    PutItemRequest put = sent.getValue();
    assertEquals("attribute_not_exists(pk)", put.conditionExpression());
    assertEquals("DESTINATION", put.item().get("sk").s());
    assertEquals("r-1", put.item().get("runId").s());
    assertEquals("token-1", put.item().get("activationId").s());
    long expected = MockedDynamo.NOW.plus(Duration.ofDays(30))
        .getEpochSecond();
    assertEquals(Long.toString(expected), put.item().get("expiresAt").n());
  }

  @Test
  void theChoiceSettledBeforeWins() {
    answersThePut(alreadySettled());
    dynamo.reads(OTHER);

    assertEquals(new MessageTarget(new RunId("r-2"),
        new ActivationId("token-9")),
        await(destinations.settle(WORKSPACE, "m-1", CHOSEN)));
  }

  @Test
  void theChoiceThatExpiredBetweenTheTwoCallsIsTheNewOne() {
    answersThePut(alreadySettled());
    dynamo.readsNothing();

    assertEquals(CHOSEN,
        await(destinations.settle(WORKSPACE, "m-1", CHOSEN)));
  }

  private void answersTheDelete(
      CompletableFuture<DeleteItemResponse> answer) {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(answer);
  }

  @Test
  void releasesOnlyTheChoiceOfTheWaitThatRefused() {
    answersTheDelete(CompletableFuture
        .completedFuture(DeleteItemResponse.builder().build()));

    await(destinations.release(WORKSPACE, "m-1", CHOSEN));

    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(dynamo.client).deleteItem(sent.capture());
    DeleteItemRequest delete = sent.getValue();
    assertEquals("WS#w-1#MESSAGE#m-1", delete.key().get("pk").s());
    assertEquals("runId = :run AND activationId = :activation",
        delete.conditionExpression());
    assertEquals("r-1", delete.expressionAttributeValues().get(":run").s());
  }

  @Test
  void theChoiceThatIsAlreadyAnotherStaysAsItIs() {
    answersTheDelete(CompletableFuture.failedFuture(
        ConditionalCheckFailedException.builder().message("other").build()));

    assertNull(await(destinations.release(WORKSPACE, "m-1", CHOSEN)));
  }

  @Test
  void anotherFailureGoesUpForTheQueueToDeliverAgain() {
    answersThePut(CompletableFuture
        .failedFuture(new IllegalStateException("fora do ar")));
    Uni<MessageTarget> settled = destinations.settle(WORKSPACE, "m-1",
        CHOSEN);

    assertThrows(IllegalStateException.class, () -> await(settled));
  }
}
