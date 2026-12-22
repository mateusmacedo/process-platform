package dev.processplatform.outbox;

import static dev.processplatform.outbox.MockedClients.await;
import static dev.processplatform.outbox.Samples.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.outbox.ChangeLog.Position;
import dev.processplatform.outbox.ChangeLog.Scope;
import dev.processplatform.outbox.ChangeLogReader.Change;
import dev.processplatform.outbox.ChangeLogReader.Page;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class ChangeLogReaderTest {

  private static final Instant UNTIL = NOW.minusSeconds(1);
  private static final Position AFTER = new Position(
      NOW.minusSeconds(60), "e-0");
  private static final Scope CARD_SCOPE = Scope.NONE.withBoard("b-1")
      .withCard("c-1");

  private final MockedClients clients = new MockedClients();
  private final ChangeLogReader reader = new ChangeLogReader(clients.dynamo,
      "board-test", Samples.CLOCK);

  private static Map<String, AttributeValue> stored(String eventId,
      Instant occurredAt, long version) {
    OutboxEvent event = new OutboxEvent(eventId, "card.moved.v1", "w-1",
        "c-1", version, "p-ana", "corr-1", "k-1", "board",
        occurredAt.toString(), "{}");
    return OutboxItem.of("w-1", event, occurredAt,
        occurredAt.plusSeconds(604800), Messages.withSchemas(),
        new ChangeLog.Entry("card", CARD_SCOPE));
  }

  private void answers(QueryResponse response) {
    when(clients.dynamo.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(response));
  }

  private static QueryResponse items(List<Map<String, AttributeValue>> rows) {
    return QueryResponse.builder().items(rows).build();
  }

  private QueryRequest sent() {
    ArgumentCaptor<QueryRequest> request = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(clients.dynamo).query(request.capture());
    return request.getValue();
  }

  @Test
  void readsTheItemsAfterThePositionInOrderWithTheirPositions() {
    Instant moved = NOW.minusSeconds(30);
    answers(items(List.of(stored("e-1", moved, 4))));

    Page page = await(reader.after("w-1", AFTER, UNTIL, 100));

    Position position = new Position(moved, "e-1");
    assertEquals(List.of(new Change(position, "card", "c-1", 4, CARD_SCOPE,
        "card.moved.v1", moved)), page.changes());
    assertEquals(Optional.of(position), page.last());
    assertFalse(page.hasMore());
    QueryRequest request = sent();
    assertEquals("gsi5", request.indexName());
    assertEquals("board-test", request.tableName());
    assertTrue(request.scanIndexForward());
    assertEquals(101, request.limit());
    assertEquals("#partition = :partition AND #sort > :after",
        request.keyConditionExpression());
    assertEquals("WS#w-1#CHANGES",
        request.expressionAttributeValues().get(":partition").s());
    assertEquals(AFTER.sortKey(),
        request.expressionAttributeValues().get(":after").s());
  }

  @Test
  void stopsAtTheFirstItemInsideTheMargin() {
    Instant settled = NOW.minusSeconds(2);
    answers(items(List.of(stored("e-1", settled, 1),
        stored("e-2", UNTIL, 2), stored("e-3", NOW, 3))));

    Page page = await(reader.after("w-1", AFTER, UNTIL, 100));

    assertEquals(1, page.changes().size());
    assertEquals(Optional.of(new Position(settled, "e-1")), page.last());
    assertFalse(page.hasMore());
  }

  @Test
  void tellsThereIsMoreWhenAnEligibleItemIsLeftAfterTheLimit() {
    List<Map<String, AttributeValue>> rows = new ArrayList<>();
    for (int index = 0; index < 3; index++) {
      rows.add(stored("e-" + index, NOW.minusSeconds(10 - index), index));
    }
    answers(items(rows));

    Page page = await(reader.after("w-1", AFTER, UNTIL, 2));

    assertEquals(2, page.changes().size());
    assertEquals(Optional.of(new Position(NOW.minusSeconds(9), "e-1")),
        page.last());
    assertTrue(page.hasMore());
  }

  @Test
  void tellsThereIsNoMoreWhenTheItemAfterTheLimitIsInsideTheMargin() {
    answers(items(List.of(stored("e-1", NOW.minusSeconds(5), 1),
        stored("e-2", NOW, 2))));

    Page page = await(reader.after("w-1", AFTER, UNTIL, 1));

    assertEquals(1, page.changes().size());
    assertFalse(page.hasMore());
  }

  @Test
  void followsTheTableWhenThePageEndsBeforeTheLimit() {
    answers(QueryResponse.builder()
        .items(List.of(stored("e-1", NOW.minusSeconds(5), 1)))
        .lastEvaluatedKey(Map.of("pk", AttributeValue.fromS("next")))
        .build());

    Page page = await(reader.after("w-1", AFTER, UNTIL, 100));

    assertTrue(page.hasMore());
  }

  @Test
  void answersAnEmptyPageWithoutPosition() {
    answers(QueryResponse.builder().items(List.of())
        .lastEvaluatedKey(Map.of()).build());

    Page page = await(reader.after("w-1", AFTER, UNTIL, 100));

    assertEquals(List.of(), page.changes());
    assertEquals(Optional.empty(), page.last());
    assertFalse(page.hasMore());
  }

  @Test
  void skipsTheExpiredItemThatTheTtlDidNotRemoveYetAndMovesPastIt() {
    Map<String, AttributeValue> expired = new HashMap<>(
        stored("e-1", NOW.minusSeconds(20), 1));
    expired.put("expiresAt", AttributeValue.fromN(
        Long.toString(NOW.getEpochSecond())));
    Map<String, AttributeValue> withoutExpiry = new HashMap<>(
        stored("e-2", NOW.minusSeconds(10), 2));
    withoutExpiry.remove("expiresAt");
    answers(items(List.of(expired, withoutExpiry)));

    Page page = await(reader.after("w-1", AFTER, UNTIL, 100));

    assertEquals(List.of(2L),
        page.changes().stream().map(Change::aggregateVersion).toList());
    assertEquals(Optional.of(new Position(NOW.minusSeconds(10), "e-2")),
        page.last());
  }

  @Test
  void skipsAnItemItCannotRead() {
    Map<String, AttributeValue> badKey = new HashMap<>(
        stored("e-1", NOW.minusSeconds(30), 1));
    badKey.put("gsi5sk", AttributeValue.fromS("not-a-key"));
    Map<String, AttributeValue> withoutType = new HashMap<>(
        stored("e-2", NOW.minusSeconds(20), 2));
    withoutType.remove("type");
    Map<String, AttributeValue> badVersion = new HashMap<>(
        stored("e-3", NOW.minusSeconds(15), 3));
    badVersion.put("aggregateVersion", AttributeValue.fromS("three"));
    Map<String, AttributeValue> notANumber = new HashMap<>(
        stored("e-4", NOW.minusSeconds(14), 4));
    notANumber.put("aggregateVersion", AttributeValue.fromN("4.5"));
    Map<String, AttributeValue> badInstant = new HashMap<>(
        stored("e-5", NOW.minusSeconds(13), 5));
    badInstant.put("occurredAt", AttributeValue.fromS("yesterday"));
    Map<String, AttributeValue> withoutInstant = new HashMap<>(
        stored("e-6", NOW.minusSeconds(12), 6));
    withoutInstant.remove("occurredAt");
    Map<String, AttributeValue> blankResource = new HashMap<>(
        stored("e-7", NOW.minusSeconds(11), 7));
    blankResource.put("resourceType", AttributeValue.fromS(" "));
    Map<String, AttributeValue> withoutAggregate = new HashMap<>(
        stored("e-8", NOW.minusSeconds(10), 8));
    withoutAggregate.remove("aggregateId");
    answers(items(List.of(badKey, withoutType, badVersion, notANumber,
        badInstant, withoutInstant, blankResource, withoutAggregate,
        stored("e-9", NOW.minusSeconds(5), 9))));

    Page page = await(reader.after("w-1", AFTER, UNTIL, 100));

    assertEquals(List.of(9L),
        page.changes().stream().map(Change::aggregateVersion).toList());
    assertEquals(Optional.of(new Position(NOW.minusSeconds(5), "e-9")),
        page.last());
  }
}
