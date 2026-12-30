package dev.processplatform.assistance.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static dev.processplatform.assistance.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.assistance.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.assistance.persistence.MockedDynamo.NONE;
import static dev.processplatform.assistance.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.outbox.WriteDisputeLines;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.Update;

class DynamoSpendReservationsTest {

  private static final SpendLimit LIMIT = new SpendLimit(10_000_000);
  private static final long CEILING = 40_000;
  private static final long COST = 12_000;
  private static final Instant END_OF_DECEMBER = Instant
      .parse("2026-12-31T23:59:00Z");
  private static final Instant START_OF_JANUARY = Instant
      .parse("2027-01-01T00:01:00Z");
  private static final Suggestion ATTEMPTED = new Scenario().pending()
      .attempted(Scenario.NOW.plusSeconds(55));
  private static final String CALL_PREFIX = "SUGGESTION#"
      + ATTEMPTED.id().value() + "#CALL#";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final WriteDisputeLines disputes = mock(WriteDisputeLines.class);
  private final DynamoSpending spending = new DynamoSpending(dynamo.client,
      new TableName("assistance"), LIMIT, disputes);
  private final SpendReservations reservations = spending;

  @Test
  void reservesTheCeilingAndRecordsTheCallTogether() {
    dynamo.transactionsCanceled();

    assertTrue(reserve(1, CEILING));

    assertEquals("SPEND#2026-12", monthWrite().key().get("sk").s());
    Put call = callPut();
    assertEquals("WS#w-1", call.item().get("pk").s());
    assertTrue(call.item().get("sk").s().startsWith(CALL_PREFIX));
    assertTrue(call.conditionExpression().contains("attribute_not_exists"));
  }

  @Test
  void letsTheTableRefuseWhatNoLongerFitsInTheMonth() {
    dynamo.transactionsCanceled();

    reserve(1, CEILING);

    Update month = monthWrite();
    assertTrue(month.conditionExpression().contains("attribute_not_exists"));
    assertTrue(month.expressionAttributeValues()
        .containsValue(AssistanceTable.number(LIMIT.micros() - CEILING)));
  }

  @Test
  void refusesTheSecondOfTwoReservationsThatDoNotBothFit() {
    dynamo.transactionsCanceled();
    assertTrue(reserve(1, LIMIT.micros()));
    dynamo.transactionsCanceled(canceled(CONDITION_FAILED, NONE));

    assertFalse(reserve(2, LIMIT.micros()));
    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void failsInsteadOfBlamingTheLimitWhenTheCallAlreadyExists() {
    dynamo.transactionsCanceled(canceled(NONE, CONDITION_FAILED));

    assertThrows(TransactionCanceledException.class,
        () -> reserve(1, CEILING));
  }

  @Test
  void holdsOnlyWithinTheRoomTheMonthStillHas() {
    dynamo.transactionsCanceled();

    reserve(1, CEILING);

    assertEquals(
        "attribute_not_exists(#committed) OR #committed <= :room",
        monthWrite().conditionExpression());
  }

  @Test
  void refusesACeilingThatNoMonthHoldsWithoutWriting() {
    assertFalse(reserve(1, LIMIT.micros() + 1));

    verify(dynamo.client, never())
        .transactWriteItems(any(TransactWriteItemsRequest.class));
  }

  @Test
  void triesAgainWhenAnotherAnswerReservesAtTheSameTime() {
    dynamo.transactionsCanceled(canceled(CONFLICT, NONE));

    assertTrue(reserve(1, CEILING));

    verify(disputes).ended(Map.of("workspaceId", "w-1", "suggestionId",
        ATTEMPTED.id().value()), 2, false);
  }

  @Test
  void keepsOneRecordForEachCallOfEachAttempt() {
    dynamo.transactionsCanceled();
    reserve(1, CEILING);
    AttributeValue first = callPut().item().get("sk");
    reserve(2, CEILING);
    AttributeValue second = callPut().item().get("sk");
    awaitResult(reservations.reserve(
        ATTEMPTED.attempted(Scenario.NOW.plusSeconds(90)), 1, CEILING,
        Scenario.NOW));
    AttributeValue nextAttempt = callPut().item().get("sk");

    assertNotEquals(first, second);
    assertNotEquals(first, nextAttempt);
  }

  @Test
  void keepsTheCallAsLongAsTheSuggestionAndTheMonthForMoreThanAYear() {
    dynamo.transactionsCanceled();

    reserve(1, CEILING);

    assertEquals(
        ATTEMPTED.expiresAt().plus(Duration.ofDays(1)).getEpochSecond(),
        Long.parseLong(callPut().item().get("expiresAt").n()));
    assertEquals(Scenario.NOW.plus(Duration.ofDays(400)).getEpochSecond(),
        Long.parseLong(TableExpressions.applied(monthWrite(), Map.of())
            .get("expiresAt").n()));
  }

  @Test
  void countsAsSpentTheReservationThatWasNeverSettled() {
    dynamo.transactionsCanceled();
    reserve(1, CEILING);

    dynamo.item(TableExpressions.applied(monthWrite(), Map.of()));

    assertEquals(new MonthlySpend(CEILING, LIMIT.micros()),
        awaitResult(spending.of(Scenario.WORKSPACE, Scenario.NOW)));
  }

  @Test
  void keepsWhatIsCommittedApartFromWhatWasSpent() {
    dynamo.transactionsCanceled();
    reserve(1, CEILING);
    Map<String, AttributeValue> month = TableExpressions
        .applied(monthWrite(), Map.of());

    assertEquals(AssistanceTable.number(CEILING), month.get("committed"));
    assertFalse(month.containsKey("spent"));

    dynamo.item(callPut().item());
    awaitResult(reservations.settle(ATTEMPTED, 1, COST, Scenario.NOW));
    Map<String, AttributeValue> settled = TableExpressions
        .applied(monthWrite(), month);

    assertEquals(AssistanceTable.number(COST), settled.get("committed"));
    assertEquals(AssistanceTable.number(COST), settled.get("spent"));
  }

  @Test
  void returnsTheDifferenceToTheMonthOfTheReservation() {
    dynamo.transactionsCanceled();
    awaitResult(reservations.reserve(ATTEMPTED, 1, CEILING, END_OF_DECEMBER));
    Map<String, AttributeValue> month = TableExpressions
        .applied(monthWrite(), Map.of());
    dynamo.item(callPut().item());

    awaitResult(
        reservations.settle(ATTEMPTED, 1, COST, START_OF_JANUARY));

    Update settled = monthWrite();
    assertEquals("SPEND#2026-12", settled.key().get("sk").s());
    dynamo.item(TableExpressions.applied(settled, month));
    assertEquals(new MonthlySpend(COST, LIMIT.micros()),
        awaitResult(spending.of(Scenario.WORKSPACE, END_OF_DECEMBER)));
  }

  @Test
  void settlesOnlyTheCallThatIsStillOpen() {
    dynamo.transactionsCanceled();
    reserve(1, CEILING);
    dynamo.item(callPut().item());

    awaitResult(reservations.settle(ATTEMPTED, 1, COST, Scenario.NOW));

    Update call = dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::update)
        .filter(update -> update != null
            && update.key().get("sk").s().startsWith(CALL_PREFIX))
        .findFirst().orElseThrow();
    assertEquals("#state = :open", call.conditionExpression());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1})
  void countsTheSettlementOnlyOnce(int refused) {
    dynamo.transactionsCanceled();
    reserve(1, CEILING);
    dynamo.item(callPut().item());
    String[] codes = {NONE, NONE};
    codes[refused] = CONDITION_FAILED;
    dynamo.transactionsCanceled(canceled(codes));

    awaitResult(reservations.settle(ATTEMPTED, 1, COST, Scenario.NOW));

    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));
    assertTrue(dynamo.transaction().transactItems().stream()
        .anyMatch(DynamoSpendReservationsTest::changesAnOpenCall));
  }

  private static boolean changesAnOpenCall(TransactWriteItem write) {
    Update update = write.update();
    if (update != null) {
      return update.key().get("sk").s().startsWith(CALL_PREFIX)
          && update.conditionExpression() != null;
    }
    Put put = write.put();
    return put != null && put.item().get("sk").s().startsWith(CALL_PREFIX)
        && put.conditionExpression() != null;
  }

  private boolean reserve(int call, long ceiling) {
    return awaitResult(
        reservations.reserve(ATTEMPTED, call, ceiling, Scenario.NOW));
  }

  private Update monthWrite() {
    return dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::update)
        .filter(update -> update != null
            && update.key().get("sk").s().startsWith("SPEND#"))
        .findFirst().orElseThrow();
  }

  private Put callPut() {
    return dynamo.transaction().transactItems().stream()
        .map(TransactWriteItem::put).filter(put -> put != null).findFirst()
        .orElseThrow();
  }
}
