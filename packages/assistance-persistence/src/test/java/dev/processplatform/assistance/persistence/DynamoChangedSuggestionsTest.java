package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionChange;
import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.support.MovingClock;
import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoChangedSuggestionsTest {

  private static final Instant SEEN = Scenario.NOW.minusSeconds(60);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoChangedSuggestions changed = new DynamoChangedSuggestions(
      dynamo.client, new TableName("assistance"),
      new MovingClock(Scenario.NOW));

  @Test
  void startsAtTheCurrentPositionWithoutReading() {
    SuggestionChanges page = after(Optional.empty());

    assertTrue(page.changes().isEmpty());
    assertFalse(page.cursor().isEmpty());
    verifyNoInteractions(dynamo.client);
  }

  @Test
  void refusesACursorItCannotRead() {
    Optional<String> unreadable = Optional.of("???");

    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> after(unreadable));

    assertEquals(AssistanceError.Code.INVALID_INPUT, refused.code());
  }

  @Test
  void refusesACursorOlderThanTheRetention() {
    String old = cursor(Scenario.NOW.minus(Duration.ofDays(8)), "s-1");

    Optional<String> expired = Optional.of(old);

    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> after(expired));

    assertEquals(AssistanceError.Code.CHANGES_CURSOR_EXPIRED,
        refused.code());
  }

  @Test
  void asksTheIndexForTheChangesOfTheWorkspace() {
    dynamo.pages(QueryResponse.builder().build());

    after(Optional.of(cursor(SEEN, "s-1")));

    QueryRequest query = dynamo.queries().get(0);
    assertEquals("gsi1", query.indexName());
    assertEquals(Integer.valueOf(ChangeFeed.PAGE_SIZE), query.limit());
    assertEquals("WS#w-1",
        query.expressionAttributeValues().get(":pk").s());
  }

  @Test
  void deliversTheChangesAfterTheCursor() {
    dynamo.pages(QueryResponse.builder()
        .items(List.of(item(SEEN.plusSeconds(1), "s-2", 7)))
        .build());

    SuggestionChanges page = after(Optional.of(cursor(SEEN, "s-1")));

    assertEquals(List.of(new SuggestionChange(new SuggestionId("s-2"),
        new PersonId("p-ana"), SuggestionIntent.EDIT_BRANCH, 7)),
        page.changes());
    assertEquals(cursor(SEEN.plusSeconds(1), "s-2"), page.cursor());
    assertFalse(page.hasMore());
  }

  @Test
  void keepsTheCursorWhenNothingChanged() {
    String cursor = cursor(SEEN, "s-1");
    dynamo.pages(QueryResponse.builder().build());

    assertEquals(cursor, after(Optional.of(cursor)).cursor());
  }

  @Test
  void saysThatAFullPageHasMore() {
    dynamo.pages(QueryResponse.builder()
        .items(List.of(item(SEEN.plusSeconds(1), "s-2", 7)))
        .lastEvaluatedKey(Map.of("pk", AssistanceTable.text("WS#w-1")))
        .build());

    assertTrue(after(Optional.of(cursor(SEEN, "s-1"))).hasMore());
  }

  /**
   * WHY: cada parte gravada leva a sugestão para o fim do índice; mudando mais
   * rápido do que a margem, ela nunca ficaria fora dela.
   */
  @Test
  void deliversTheSuggestionThatIsStillChangingWithoutMovingTheCursor() {
    Instant settled = Scenario.NOW.minusSeconds(5);
    dynamo.pages(QueryResponse.builder()
        .items(List.of(item(settled, "s-2", 7),
            item(Scenario.NOW.minusMillis(200), "s-3", 9)))
        .build());

    SuggestionChanges page = after(Optional.of(cursor(SEEN, "s-1")));

    assertEquals(List.of(Long.valueOf(7), Long.valueOf(9)),
        page.changes().stream().map(SuggestionChange::revision).toList());
    assertEquals(cursor(settled, "s-2"), page.cursor());
  }

  @Test
  void readsUpToTheNewestChange() {
    dynamo.pages(QueryResponse.builder().build());

    after(Optional.of(cursor(SEEN, "s-1")));

    QueryRequest query = dynamo.queries().get(0);
    assertEquals("#pk = :pk AND #sk > :from", query.keyConditionExpression());
    assertEquals(AssistanceTable.changeSort(SEEN, "s-1"),
        query.expressionAttributeValues().get(":from").s());
  }

  /** WHY: pedir de novo na hora só repetiria a mesma página até ela assentar. */
  @Test
  void doesNotAskForMoreWhileTheEndOfTheFullPageIsStillChanging() {
    dynamo.pages(QueryResponse.builder()
        .items(List.of(item(Scenario.NOW.minusMillis(200), "s-3", 9)))
        .lastEvaluatedKey(Map.of("pk", AssistanceTable.text("WS#w-1")))
        .build());

    assertFalse(after(Optional.of(cursor(SEEN, "s-1"))).hasMore());
  }

  private SuggestionChanges after(Optional<String> cursor) {
    return awaitResult(changed.after(Scenario.WORKSPACE, cursor));
  }

  private static String cursor(Instant at, String id) {
    return ChangeFeed.cursorOf(new ChangeLog.Position(at, id));
  }

  private static Map<String, AttributeValue> item(Instant at, String id,
      long revision) {
    return Map.of("gsi1sk",
        AssistanceTable.text(AssistanceTable.changeSort(at, id)),
        "personId", AssistanceTable.text("p-ana"), "intent",
        AssistanceTable.text(SuggestionIntent.EDIT_BRANCH.value()),
        "revision", AssistanceTable.number(revision));
  }
}
