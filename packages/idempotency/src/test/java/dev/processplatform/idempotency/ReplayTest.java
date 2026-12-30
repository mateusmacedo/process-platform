package dev.processplatform.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;

import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.Test;

class ReplayTest {

  private static final ReceiptScope SCOPE = new ReceiptScope("person",
      new IdempotencyKey("key-1"));

  private final Receipts stored = scope -> Uni.createFrom().item(
      scope.equals(SCOPE) ? new Receipt("hash", "first result") : null);

  @Test
  void findsTheReceiptOfTheSameRequest() {
    Receipt receipt = find(SCOPE, "hash");

    assertNotNull(receipt, "the receipt of the same key and request");
    assertEquals("first result", receipt.result(String.class));
  }

  @Test
  void refusesTheSameKeyWithAnotherRequest() {
    IdempotencyRefusal refusal = assertThrows(IdempotencyRefusal.class,
        () -> find(SCOPE, "another hash"));

    assertEquals(IdempotencyRefusal.Code.KEY_REUSED, refusal.code());
  }

  @Test
  void findsNothingForANewKey() {
    ReceiptScope unseen = new ReceiptScope("person",
        new IdempotencyKey("key-2"));

    assertNull(find(unseen, "hash"));
  }

  @Test
  void keepsAReceiptForADay() {
    assertEquals(Duration.ofHours(24), Receipts.DEFAULT_LIFETIME);
  }

  private Receipt find(ReceiptScope scope, String requestHash) {
    return Replay.find(stored, scope, requestHash).await()
        .atMost(Duration.ofSeconds(5));
  }
}
