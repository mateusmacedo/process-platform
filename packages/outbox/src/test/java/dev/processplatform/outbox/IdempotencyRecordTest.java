package dev.processplatform.outbox;

import static dev.processplatform.outbox.Samples.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class IdempotencyRecordTest {

  private static final Map<String, AttributeValue> KEY = ItemAttributes
      .keyOf("WS#w-1#IDEMPOTENCY#p-ana#k-1", "RECEIPT");
  private static final Map<String, AttributeValue> IMAGE = Map.of("sk",
      AttributeValue.fromS("CARD"));

  @Test
  void keepsTheHashTheOutcomeTheImageAndTheExpiration() {
    Map<String, AttributeValue> item = IdempotencyRecord.item(KEY, "hash-1",
        "CREATED", IMAGE, NOW);

    assertEquals(KEY.get("pk"), item.get("pk"));
    assertEquals(KEY.get("sk"), item.get("sk"));
    assertEquals("hash-1", IdempotencyRecord.requestHash(item));
    assertEquals("CREATED", IdempotencyRecord.outcome(item));
    assertEquals(IMAGE, IdempotencyRecord.result(item));
    assertEquals(Long.toString(NOW.getEpochSecond()),
        item.get("expiresAt").n());
  }

  @Test
  void keepsNoImageWhenTheCommandDeletedTheResource() {
    Map<String, AttributeValue> item = IdempotencyRecord.item(KEY, "hash-1",
        "DELETED", null, NOW);

    assertFalse(item.containsKey("result"));
    assertNull(IdempotencyRecord.result(item));
  }

  @Test
  void refusesTheReceiptThatLostTheImageOfAKeptResource() {
    Map<String, AttributeValue> kept = IdempotencyRecord.item(KEY, "hash-1",
        "CHANGED", IMAGE, NOW);
    Map<String, AttributeValue> lost = IdempotencyRecord.item(KEY, "hash-1",
        "CHANGED", null, NOW);

    assertEquals(IMAGE, IdempotencyRecord.keptResult(kept));
    assertThrows(IllegalStateException.class,
        () -> IdempotencyRecord.keptResult(lost));
  }

  @Test
  void expiresAtTheInstantOfTheTtl() {
    Map<String, AttributeValue> item = IdempotencyRecord.item(KEY, "hash-1",
        "CHANGED", IMAGE, NOW);

    assertFalse(IdempotencyRecord.expired(item, NOW.minusSeconds(1)));
    assertTrue(IdempotencyRecord.expired(item, NOW));
  }
}
