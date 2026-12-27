package dev.processplatform.run.persistence;

import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.run.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.NONE;
import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.port.out.StartOccurrences.Recording;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/** As ocorrências dos Inícios, o pedido do cartão e as chaves reservadas. */
class DynamoStartOccurrencesTest {

  private static final StartKey ORDER = new StartKey("p-buy", "key-pedido",
      "Pedido", "a1b2");
  private static final StartKey STORE = new StartKey("p-buy", "key-loja",
      "Loja", "c3d4");
  private static final StartOccurrence OCCURRENCE = new StartOccurrence(
      StartSamples.binding(StartSamples.byMessage("s-1", "pagamento")),
      StartSamples.byMessage("s-1", "pagamento"), "m-1", ACTIVATED,
      Map.of("numero", 7341), CausalChain.of(2, "auto-1"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoStartOccurrences occurrences = new DynamoStartOccurrences(
      dynamo.client, CONFIG, CLOCK);

  private Recording recorded(StartKey... keys) {
    return await(occurrences.register(OCCURRENCE, "corr-1", List.of(keys)));
  }

  private List<Map<String, AttributeValue>> written(StartKey... keys) {
    dynamo.acceptsWrites();
    assertEquals(new Recording.Recorded(), recorded(keys));
    List<Put> puts = dynamo.puts();
    puts.forEach(put -> assertEquals("attribute_not_exists(pk)",
        put.conditionExpression()));
    return puts.stream().map(Put::item).toList();
  }

  @Test
  void recordsTheOccurrenceTheRequestAndEachKeyTogether() {
    List<Map<String, AttributeValue>> items = written(ORDER, STORE);

    assertEquals(4, items.size());
    Map<String, AttributeValue> occurrence = items.get(0);
    assertEquals("WS#w-1#OCCURRENCE#m-1", occurrence.get("pk").s());
    assertEquals("b-1#k-buy#s-1", occurrence.get("sk").s());
    assertEquals(OCCURRENCE.id(), occurrence.get("occurrenceId").s());
    assertEquals(OCCURRENCE.run().value(), occurrence.get("runId").s());
    assertEquals(
        Long.toString(NOW.plus(Duration.ofDays(30)).getEpochSecond()),
        occurrence.get("expiresAt").n());
    Map<String, AttributeValue> key = items.get(2);
    assertEquals("WS#w-1#CORRELATION#p-buy", key.get("pk").s());
    assertEquals("key-pedido#a1b2", key.get("sk").s());
    assertEquals("Pedido", key.get("keyName").s());
    assertEquals(NOW.toString(), key.get("heldSince").s());
    assertFalse(key.containsKey("expiresAt"));
    assertEquals("key-loja#c3d4", items.get(3).get("sk").s());
  }

  @Test
  void theRequestOfTheCardFollowsTheContractOfTheBoard() {
    OutboxEvent event = dev.processplatform.outbox.OutboxItem
        .eventOf(written().get(1)).orElseThrow();

    assertEquals("card.start-requested.v1", event.type());
    assertEquals("w-1", event.workspaceId());
    assertEquals(OCCURRENCE.run().value(), event.aggregateId());
    assertEquals(1, event.aggregateVersion());
    assertEquals("system", event.actor());
    assertEquals("corr-1", event.correlationId());
    assertEquals(OCCURRENCE.id(), event.causationId());
    assertEquals("run", event.origin());
    assertEquals(ACTIVATED.toString(), event.occurredAt());
    assertEquals(2, event.chainDepth());
    assertEquals("auto-1", event.automationId());
    assertEquals(
        """
            {"occurrenceId":"b-1/k-buy/s-1/m-1","runId":"%s",\
            "boardId":"b-1","bindingKey":"k-buy","bindingVersion":3,\
            "processId":"p-buy","processVersion":2,\
            "title":"Compras: Início s-1",\
            "start":{"nodeId":"s-1","kind":"message",\
            "definitionId":"def-s-1","values":{"numero":7341}}}"""
            .formatted(OCCURRENCE.run().value()),
        event.body());
  }

  @Test
  void theSameOccurrenceAsksWithTheSameEvent() {
    String first = written().get(1).get("eventId").s();
    MockedDynamo other = new MockedDynamo();
    other.acceptsWrites();
    await(new DynamoStartOccurrences(other.client, CONFIG, CLOCK)
        .register(OCCURRENCE, "corr-2", List.of()));

    assertEquals(first, other.puts().get(1).item().get("eventId").s());
  }

  @Test
  void theOccurrenceRecordedBeforeIsKnownEvenWithItsOwnKeysReserved() {
    Map<String, AttributeValue> before = Map.of("occurrenceId",
        RunTable.text(OCCURRENCE.id()), "runId", RunTable.text("r-9"),
        "occurredAt", RunTable.text("2026-12-10T11:00:00Z"));
    dynamo.refusesWrites(
        canceled(CONDITION_FAILED, CONDITION_FAILED, CONDITION_FAILED));
    dynamo.reads(before);

    assertEquals(
        new Recording.Known(new RecordedStart(OCCURRENCE.id(),
            new RunId("r-9"), ACTIVATED.minusSeconds(3600))),
        recorded(ORDER));
    assertEquals("WS#w-1#OCCURRENCE#m-1", dynamo.get().key().get("pk").s());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void theRequestAlreadyInTheOutboxAlsoMeansTheOccurrenceIsKnown() {
    dynamo.reads(written().get(0));
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));

    assertEquals(new Recording.Known(new RecordedStart(OCCURRENCE.id(),
        OCCURRENCE.run(), ACTIVATED)), recorded());
  }

  @Test
  void theKeyOfAnotherRunTellsWhoHasIt() {
    dynamo.refusesWrites(canceled(NONE, NONE, NONE, CONDITION_FAILED));
    dynamo.reads(Map.of("runId", RunTable.text("r-9"), "keyName",
        RunTable.text("Loja"), "heldSince",
        RunTable.text("2026-12-10T11:00:00Z")));

    assertEquals(
        new Recording.Held(new StartKeyHolder(STORE, new RunId("r-9"),
            ACTIVATED.minusSeconds(3600))),
        recorded(ORDER, STORE));
    assertEquals("key-loja#c3d4", dynamo.get().key().get("sk").s());
  }

  @Test
  void theKeyReleasedAfterTheRefusalAsksForAnotherTry() {
    dynamo.refusesWrites(canceled(NONE, NONE, CONDITION_FAILED));
    dynamo.readsNothing();

    assertEquals(RunError.Code.CONFLICT, failsToRecord(ORDER).code());
  }

  @Test
  void theDisputedTransactionAsksForAnotherTry() {
    dynamo.refusesWrites(canceled(NONE, NONE, "TransactionConflict"));

    assertEquals(RunError.Code.CONFLICT, failsToRecord(ORDER).code());
  }

  private RunError failsToRecord(StartKey key) {
    return assertThrows(RunError.class, () -> recorded(key));
  }

  @Test
  void theCancellationForAnotherReasonFails() {
    dynamo.refusesWrites(canceled(NONE, NONE, "ThrottlingError"));

    assertThrows(TransactionCanceledException.class, () -> recorded(ORDER));
  }

  @Test
  void readsWhatTheCauseStarted() {
    Map<String, AttributeValue> item = written().get(0);
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            QueryResponse.builder().items(List.of(item)).build()));

    assertEquals(
        List.of(new RecordedStart(OCCURRENCE.id(), OCCURRENCE.run(),
            ACTIVATED)),
        await(occurrences.causedBy(WORKSPACE, "m-1")));
  }

  @Test
  void theKeyIsReleasedOnlyFromTheRunThatHadIt() {
    StartKeyHolder holder = new StartKeyHolder(ORDER, new RunId("r-9"),
        ACTIVATED);
    answersTheDelete(CompletableFuture
        .completedFuture(DeleteItemResponse.builder().build()));

    await(occurrences.release(WORKSPACE, holder));

    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(dynamo.client).deleteItem(sent.capture());
    assertEquals("runId = :run", sent.getValue().conditionExpression());
    assertEquals("r-9",
        sent.getValue().expressionAttributeValues().get(":run").s());
    assertEquals("key-pedido#a1b2", sent.getValue().key().get("sk").s());
  }

  @Test
  void theKeyThatAnotherRunTookInTheMeantimeStaysWithIt() {
    answersTheDelete(CompletableFuture
        .failedFuture(ConditionalCheckFailedException.builder()
            .message("condição").build()));
    Uni<Void> released = occurrences.release(WORKSPACE,
        new StartKeyHolder(ORDER, new RunId("r-9"), ACTIVATED));

    assertDoesNotThrow(() -> await(released));
  }

  private void answersTheDelete(
      CompletableFuture<DeleteItemResponse> answer) {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(answer);
  }
}
