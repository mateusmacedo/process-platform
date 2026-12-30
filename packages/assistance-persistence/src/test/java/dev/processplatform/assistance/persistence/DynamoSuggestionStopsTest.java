package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.support.MovingClock;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

class DynamoSuggestionStopsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final MovingClock clock = new MovingClock(Scenario.NOW);
  private final DynamoSuggestions suggestions = new DynamoSuggestions(
      dynamo.client, new TableName("assistance"), clock);
  private final Suggestion pending = new Scenario().pending();

  @Test
  void asksToStopOnlyTheSuggestionThatStillWaits() {
    dynamo.writes();

    assertTrue(awaitResult(
        suggestions.requestStop(Scenario.WORKSPACE, pending.id())));

    UpdateItemRequest update = dynamo.update();
    assertEquals("#status = :pending", update.conditionExpression());
    assertEquals("pending",
        update.expressionAttributeValues().get(":pending").s());
    assertTrue(update.updateExpression().contains("if_not_exists"));
  }

  @Test
  void saysThatTheSuggestionNoLongerWaits() {
    dynamo.refusesTheCondition();

    assertFalse(awaitResult(
        suggestions.requestStop(Scenario.WORKSPACE, pending.id())));
  }

  @Test
  void tellsWhoAnswersToGoOn() {
    dynamo.item(SuggestionItems.of(pending));

    assertEquals(SuggestionControl.RUNNING, control());
  }

  @Test
  void tellsWhoAnswersToStop() {
    Map<String, AttributeValue> item = new HashMap<>(
        SuggestionItems.of(pending));
    item.put(SuggestionItems.STOP_REQUESTED_AT,
        AssistanceTable.instant(Scenario.NOW));
    dynamo.item(item);

    assertEquals(SuggestionControl.STOP_REQUESTED, control());
  }

  @Test
  void tellsWhoAnswersThatTheSuggestionEnded() {
    Map<String, AttributeValue> item = new HashMap<>(
        SuggestionItems.of(pending));
    item.put(SuggestionItems.STATUS, AssistanceTable.text("cancelled"));
    dynamo.item(item);

    assertEquals(SuggestionControl.ENDED, control());
  }

  @Test
  void listsWhatStillWaitsInEveryPageAndSkipsTheForgotten() {
    Map<String, AttributeValue> first = SuggestionItems.of(pending);
    Map<String, AttributeValue> forgotten = new HashMap<>(first);
    forgotten.put("expiresAt", AssistanceTable
        .number(Scenario.NOW.minus(Duration.ofDays(1)).getEpochSecond()));
    dynamo.pages(
        QueryResponse.builder().items(List.of(forgotten))
            .lastEvaluatedKey(Map.of("pk", AssistanceTable.text("WS#w-1")))
            .build(),
        QueryResponse.builder().items(List.of(first)).build());

    assertEquals(List.of(pending),
        awaitResult(suggestions.pendingIn(Scenario.WORKSPACE)));
    QueryRequest query = dynamo.queries().get(0);
    assertTrue(query.consistentRead());
    assertEquals("pending",
        query.expressionAttributeValues().get(":pending").s());
  }

  @Test
  void asksOnlyForThePartsAfterTheSequence() {
    dynamo.pages(QueryResponse.builder().build());

    awaitResult(suggestions.partsAfter(Scenario.WORKSPACE, pending.id(), 3));

    Map<String, AttributeValue> values = dynamo.queries().get(0)
        .expressionAttributeValues();
    String prefix = "SUGGESTION#" + pending.id().value() + "#PART#";
    assertEquals(prefix + "000000004", values.get(":from").s());
    assertEquals(prefix + "~", values.get(":to").s());
  }

  private SuggestionControl control() {
    return awaitResult(
        suggestions.control(Scenario.WORKSPACE, pending.id()));
  }
}
