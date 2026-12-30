package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static dev.processplatform.assistance.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.assistance.persistence.MockedDynamo.CONFLICT;
import static dev.processplatform.assistance.persistence.MockedDynamo.NONE;
import static dev.processplatform.assistance.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.outbox.WriteDisputeLines;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class DynamoSpendingTest {

  private static final SpendLimit LIMIT = new SpendLimit(10_000_000);
  private static final Instant LEASE_END = Scenario.NOW.plusSeconds(55);
  private static final Suggestion ATTEMPTED = new Scenario().pending()
      .attempted(LEASE_END);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final WriteDisputeLines disputes = mock(WriteDisputeLines.class);
  private final DynamoSpending spending = new DynamoSpending(dynamo.client,
      new TableName("assistance"), LIMIT, disputes);

  @Test
  void startsEachMonthWithNothingSpent() {
    dynamo.noItem();

    MonthlySpend spend = awaitResult(
        spending.of(Scenario.WORKSPACE, Scenario.NOW));

    assertEquals(new MonthlySpend(0, LIMIT.micros()), spend);
    assertEquals("SPEND#2026-12", dynamo.read().key().get("sk").s());
  }

  @Test
  void readsWhatTheMonthAlreadySpent() {
    dynamo.item(Map.of("committed", AssistanceTable.number(2_500),
        "spent", AssistanceTable.number(900)));

    assertEquals(new MonthlySpend(2_500, LIMIT.micros()),
        awaitResult(spending.of(Scenario.WORKSPACE, Scenario.NOW)));
  }

  @Test
  void failsWhenTheDisputeOfAReservationDoesNotEnd() {
    TransactionCanceledException conflict = canceled(CONFLICT, NONE);
    dynamo.transactionsCanceled(conflict, conflict, conflict, conflict,
        conflict);
    Uni<Boolean> reserved = spending.reserve(ATTEMPTED, 1, 1_200,
        Scenario.NOW);

    TransactionCanceledException failure = assertThrows(
        TransactionCanceledException.class, () -> awaitResult(reserved));

    assertSame(conflict, failure);
    verify(disputes).ended(ids(), 5, true);
  }

  @Test
  void triesAgainWhenAnotherAnswerSettlesAtTheSameTime() {
    dynamo.transactionsCanceled();
    awaitResult(spending.reserve(ATTEMPTED, 1, 1_200, Scenario.NOW));
    dynamo.item(dynamo.written().item());
    dynamo.transactionsCanceled(canceled(CONFLICT, NONE),
        canceled(NONE, CONFLICT));

    awaitResult(spending.settle(ATTEMPTED, 1, 800, Scenario.NOW));

    verify(disputes).ended(ids(), 3, false);
  }

  @Test
  void refusesALimitThatWouldNeverAllowACall() {
    assertThrows(IllegalArgumentException.class, () -> new SpendLimit(0));
  }

  private static Map<String, String> ids() {
    return Map.of("workspaceId", "w-1", "suggestionId",
        ATTEMPTED.id().value());
  }
}
