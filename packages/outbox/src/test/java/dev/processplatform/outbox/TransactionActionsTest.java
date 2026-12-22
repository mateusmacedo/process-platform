package dev.processplatform.outbox;

import static dev.processplatform.outbox.Samples.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

class TransactionActionsTest {

  private static final Map<String, AttributeValue> ITEM = ItemAttributes
      .keyOf("WS#w-1#RUN#r-1", "RUN");

  @Test
  void writesAnItemThatCannotExistYet() {
    Put put = TransactionActions.putIfAbsent("t", ITEM).put();

    assertEquals("t", put.tableName());
    assertEquals(ITEM, put.item());
    assertEquals("attribute_not_exists(pk)", put.conditionExpression());
  }

  @Test
  void writesAnItemOverTheRevisionRead() {
    Put put = TransactionActions.putOverRevision("t", ITEM, 4).put();

    assertEquals("#revision = :revision", put.conditionExpression());
    assertEquals(Map.of("#revision", "revision"),
        put.expressionAttributeNames());
    assertEquals(Map.of(":revision", AttributeValue.fromN("4")),
        put.expressionAttributeValues());
  }

  @Test
  void writesAReceiptThatIsAbsentOrExpired() {
    Put put = TransactionActions.putIfAbsentOrExpired("t", ITEM, NOW).put();

    assertEquals("attribute_not_exists(pk) OR #expiresAt <= :now",
        put.conditionExpression());
    assertEquals(Map.of("#expiresAt", "expiresAt"),
        put.expressionAttributeNames());
    assertEquals(
        Map.of(":now", AttributeValue.fromN(Long.toString(
            NOW.getEpochSecond()))),
        put.expressionAttributeValues());
  }

  @Test
  void findsTheActionWhoseConditionFailed() {
    TransactionCanceledException canceled = canceled("None",
        "ConditionalCheckFailed");

    assertFalse(TransactionActions.refusedAt(canceled, 0));
    assertTrue(TransactionActions.refusedAt(canceled, 1));
    assertFalse(TransactionActions.refusedAt(canceled, 2));
  }

  @Test
  void tellsADisputedTransactionFromARefusedOne() {
    assertTrue(TransactionActions
        .disputed(canceled("None", "TransactionConflict")));
    assertFalse(TransactionActions
        .disputed(canceled("ConditionalCheckFailed", "None")));
  }

  @Test
  void readsACancellationWithoutReasonsAsNeitherRefusedNorDisputed() {
    TransactionCanceledException canceled = canceled();

    assertFalse(TransactionActions.refusedAt(canceled, 0));
    assertFalse(TransactionActions.disputed(canceled));
  }

  static TransactionCanceledException canceled(String... codes) {
    CancellationReason[] reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build())
        .toArray(CancellationReason[]::new);
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(reasons).build();
  }
}
