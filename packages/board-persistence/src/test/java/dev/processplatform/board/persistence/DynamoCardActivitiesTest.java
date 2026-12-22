package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.MockedDynamo.NOW;
import static dev.processplatform.board.persistence.MockedDynamo.await;
import static dev.processplatform.board.persistence.MockedDynamo.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoCardActivitiesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final CardId CARD = new CardId("card-1");
  private static final String SORT = "ACTIVITY#2026-12-05T12:00:00.000000000Z#e-2";
  private static final CardActivity MOVED = new CardActivity("e-2",
      "card.moved.v1", "p-ana", NOW, "req-1", Optional.of("key-1"),
      "{\"fromColumnId\":\"c-todo\",\"toColumnId\":\"c-doing\"}");
  private static final CardActivity EARLIER = new CardActivity("e-1",
      "card.created.v1", "system", NOW.minusSeconds(60), "req-0",
      Optional.empty(), "{\"title\":\"Comprar café\"}");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoCardActivities activities = new DynamoCardActivities(
      dynamo.enhanced, MockedDynamo.CONFIG);

  private static Map<String, AttributeValue> stored(CardActivity activity) {
    return row(ActivityItem.class,
        ActivityItem.of(WORKSPACE, CARD, activity));
  }

  @Test
  void listsTheHistoryFromTheMostRecentWithTheCursorOfTheNext() {
    Map<String, AttributeValue> last = Map.of("pk",
        AttributeValue.fromS("WS#w-1#CARD#card-1"), "sk",
        AttributeValue.fromS(SORT));
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(stored(MOVED), stored(EARLIER))).lastEvaluatedKey(last)
        .build());

    CardActivities.Results page = await(activities.list(WORKSPACE,
        new CardActivities.Listing(CARD, null, 20)));

    assertEquals(List.of(MOVED, EARLIER), page.entries());
    assertEquals(SORT, ActivityCursor.decode(WORKSPACE, CARD,
        page.nextCursor()).orElseThrow().get("sk").s());
    QueryRequest sent = dynamo.queries().get(0);
    assertFalse(sent.hasExclusiveStartKey());
    assertFalse(sent.scanIndexForward());
    assertTrue(sent.consistentRead());
    assertEquals(20, sent.limit());
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("ACTIVITY#")));
    assertTrue(sent.expressionAttributeValues()
        .containsValue(AttributeValue.fromS("WS#w-1#CARD#card-1")));
  }

  @Test
  void continuesFromTheCursorAndEndsWithoutOne() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());
    String cursor = ActivityCursor.encode(Map.of("sk",
        AttributeValue.fromS(SORT)));

    CardActivities.Results page = await(activities.list(WORKSPACE,
        new CardActivities.Listing(CARD, cursor, 20)));

    assertNull(page.nextCursor());
    assertEquals(SORT,
        dynamo.queries().get(0).exclusiveStartKey().get("sk").s());
  }

  @Test
  void keepsTheRecordWrittenBeforeTheCauseWithoutIt() {
    Map<String, AttributeValue> withoutCause = stored(EARLIER);

    dynamo.queryPages(QueryResponse.builder().items(List.of(withoutCause))
        .build());

    CardActivity read = await(activities.list(WORKSPACE,
        new CardActivities.Listing(CARD, null, 20))).entries().get(0);
    assertFalse(withoutCause.containsKey("causationId"));
    assertEquals(Optional.empty(), read.causationId());
  }

  @Test
  void ordersTheKeysByTheInstantAndThenByTheEventId() {
    Instant instant = Instant.parse("2026-12-05T12:00:00Z");
    String sameInstantLow = BoardTable.activity(instant, "a-1");
    String sameInstantHigh = BoardTable.activity(instant, "f-9");
    String later = BoardTable.activity(instant.plusMillis(1), "0-0");
    String earlier = BoardTable.activity(instant.minusSeconds(1), "z-9");
    List<String> keys = new ArrayList<>(
        List.of(sameInstantLow, earlier, later, sameInstantHigh));

    keys.sort(Comparator.reverseOrder());

    assertEquals(List.of(later, sameInstantHigh, sameInstantLow, earlier),
        keys);
  }

  @Test
  void refusesACursorItDidNotGive() {
    BoardError notBase64 = assertThrows(BoardError.class,
        () -> ActivityCursor.decode(WORKSPACE, CARD, "%%%"));
    String otherItem = ActivityCursor.encode(Map.of("sk",
        AttributeValue.fromS("COMMENT#2026")));
    BoardError notActivity = assertThrows(BoardError.class,
        () -> ActivityCursor.decode(WORKSPACE, CARD, otherItem));
    String bare = ActivityCursor.encode(Map.of("sk",
        AttributeValue.fromS("ACTIVITY#")));
    BoardError empty = assertThrows(BoardError.class,
        () -> ActivityCursor.decode(WORKSPACE, CARD, bare));

    assertEquals(Code.INVALID_INPUT, notBase64.code());
    assertEquals(Code.INVALID_INPUT, notActivity.code());
    assertEquals(Code.INVALID_INPUT, empty.code());
    assertTrue(ActivityCursor.decode(WORKSPACE, CARD, " ").isEmpty());
    assertTrue(ActivityCursor.decode(WORKSPACE, CARD, null).isEmpty());
    assertNull(ActivityCursor.encode(Map.of()));
    assertNull(ActivityCursor.encode(null));
  }
}
