package dev.processplatform.run.persistence;

import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions.Stored;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/** Os vínculos por evento e a última ocorrência de cada Início na tabela. */
class DynamoStartSubscriptionsTest {

  private static final StartBinding ACTIVE = StartSamples.binding(
      StartSamples.byCycle("s-1", "R/PT1H"),
      StartSamples.timed("s-2",
          new StartSchedule("2026-12-31T09:00", null, "America/Sao_Paulo")),
      StartSamples.bySignal("s-3", "parada"),
      StartSamples.byMessage("s-4", "pagamento"),
      StartSamples.broken("s-5", "Não há abertura."));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoStartSubscriptions subscriptions = subscriptionsOn(
      dynamo);

  private static DynamoStartSubscriptions subscriptionsOn(
      MockedDynamo dynamo) {
    return new DynamoStartSubscriptions(dynamo.client, CONFIG, CLOCK);
  }

  private static void answersThePut(MockedDynamo dynamo,
      CompletableFuture<PutItemResponse> answer) {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(answer);
  }

  private static CompletableFuture<PutItemResponse> written() {
    return CompletableFuture
        .completedFuture(PutItemResponse.builder().build());
  }

  private static CompletableFuture<PutItemResponse> refused() {
    return CompletableFuture.failedFuture(ConditionalCheckFailedException
        .builder().message("condição").build());
  }

  private static PutItemRequest sentTo(MockedDynamo dynamo) {
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    return sent.getValue();
  }

  /** O item que a gravação dada escreve. */
  private static Map<String, AttributeValue> itemOf(
      Function<DynamoStartSubscriptions, Uni<?>> write) {
    MockedDynamo other = new MockedDynamo();
    answersThePut(other, written());
    await(write.apply(subscriptionsOn(other)));
    return sentTo(other).item();
  }

  @SafeVarargs
  private void answersTheQuery(Map<String, AttributeValue>... items) {
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            QueryResponse.builder().items(items).build()));
  }

  private static LastStart last(Optional<StartRefusal> refusal,
      Optional<LastStart.Count> count) {
    return new LastStart(BOARD, BINDING.key(), "s-1", ACTIVATED,
        refusal.isPresent() ? Optional.empty() : Optional.of(new RunId("r-1")),
        refusal, count);
  }

  @Test
  void theActiveBindingIsReadAsItWasWritten() {
    dynamo.reads(itemOf(stored -> stored.activate(ACTIVE)));

    assertEquals(new Stored(3, Optional.of(ACTIVE)),
        await(subscriptions.of(WORKSPACE, BOARD, BINDING.key())));
    assertTrue(dynamo.get().consistentRead());
    assertEquals("WS#w-1#STARTS", dynamo.get().key().get("pk").s());
    assertEquals("b-1#k-buy", dynamo.get().key().get("sk").s());
  }

  @Test
  void theBindingThatWasNeverWrittenHasNoVersion() {
    dynamo.readsNothing();

    assertEquals(Stored.nothing(),
        await(subscriptions.of(WORKSPACE, BOARD, BINDING.key())));
  }

  @Test
  void theActivationOnlyReplacesAnEarlierVersionOrItself() {
    answersThePut(dynamo, written());

    assertTrue(await(subscriptions.activate(ACTIVE)));

    PutItemRequest sent = sentTo(dynamo);
    assertEquals("attribute_not_exists(pk) OR bindingVersion < :version"
        + " OR (bindingVersion = :version AND attribute_exists(starts))",
        sent.conditionExpression());
    assertEquals("3", sent.expressionAttributeValues().get(":version").n());
    assertFalse(sent.item().containsKey("expiresAt"));
  }

  @Test
  void saysWhenANewerVersionWasThereFirst() {
    answersThePut(dynamo, refused());

    assertFalse(await(subscriptions.activate(ACTIVE)));
    assertFalse(await(subscriptions.retire(WORKSPACE, BOARD, BINDING)));
  }

  @Test
  void theRetiredBindingKeepsOnlyTheVersionUntilNoOldMessageCanComeBack() {
    answersThePut(dynamo, written());

    assertTrue(await(subscriptions.retire(WORKSPACE, BOARD, BINDING)));

    PutItemRequest sent = sentTo(dynamo);
    assertEquals("attribute_not_exists(pk) OR bindingVersion <= :version",
        sent.conditionExpression());
    assertFalse(sent.item().containsKey("starts"));
    assertEquals(
        Long.toString(NOW.plus(Duration.ofDays(30)).getEpochSecond()),
        sent.item().get("expiresAt").n());
    dynamo.reads(sent.item());
    assertEquals(new Stored(3, Optional.empty()),
        await(subscriptions.of(WORKSPACE, BOARD, BINDING.key())));
  }

  @Test
  void readsOnlyTheActiveBindingsOfTheWorkspace() {
    answersTheQuery(itemOf(stored -> stored.activate(ACTIVE)),
        itemOf(stored -> stored.retire(WORKSPACE, BOARD, BINDING)));

    assertEquals(List.of(ACTIVE), await(subscriptions.activeIn(WORKSPACE)));
  }

  @Test
  void theLastOccurrenceIsReadAsItWasWritten() {
    LastStart fired = last(Optional.empty(),
        Optional.of(new LastStart.Count(ACTIVATED.minusSeconds(3600), 1)));
    LastStart refusedOne = last(Optional.of(StartRefusal.CHAIN_TOO_DEEP),
        Optional.empty());
    answersTheQuery(itemOf(stored -> stored.occurred(WORKSPACE, fired)),
        itemOf(stored -> stored.occurred(WORKSPACE, refusedOne)));

    assertEquals(List.of(fired, refusedOne),
        await(subscriptions.lastIn(WORKSPACE, BOARD)));
  }

  @Test
  void anEarlierOccurrenceDoesNotReplaceTheLastOne() {
    answersThePut(dynamo, refused());

    await(subscriptions.occurred(WORKSPACE,
        last(Optional.empty(), Optional.empty())));

    PutItemRequest sent = sentTo(dynamo);
    assertEquals("attribute_not_exists(pk) OR occurredAt <= :occurredAt",
        sent.conditionExpression());
    assertEquals("WS#w-1#STARTS#BOARD#b-1", sent.item().get("pk").s());
    assertEquals("k-buy#s-1", sent.item().get("sk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z",
        sent.expressionAttributeValues().get(":occurredAt").s());
  }
}
