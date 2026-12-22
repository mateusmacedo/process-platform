package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.NOW;
import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.ANA;
import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.IdempotencyKey;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class DynamoReceiptsTest {

  private static final IdempotencyKey KEY = new IdempotencyKey("k-decide");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoReceipts receipts = new DynamoReceipts(dynamo.client,
      MockedDynamo.CONFIG, MockedDynamo.CLOCK);

  private static Map<String, AttributeValue> receipt(Instant expiresAt) {
    return ReceiptItem.of(WORKSPACE, TASK,
        TaskSamples.context(ANA, "k-decide"), Outcome.CREATED,
        TaskItem.of(WORKSPACE, TaskSamples.decidedTask(), STORED), expiresAt);
  }

  private Receipt found() {
    return await(receipts.find(WORKSPACE, ANA, KEY, TASK));
  }

  @Test
  void readsTheReceiptOfTheKeyOnTheTaskWithAStrongRead() {
    dynamo.reads(receipt(NOW.plusSeconds(1)));

    Receipt receipt = found();

    assertEquals("hash-k-decide", receipt.requestHash());
    assertEquals(Outcome.CREATED, receipt.outcome());
    assertEquals(TaskSamples.revised(TaskSamples.decidedTask(), STORED),
        receipt.result());
    assertTrue(dynamo.get().consistentRead());
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#k-decide",
        dynamo.get().key().get("pk").s());
    assertEquals("TASK#r-1.token-1", dynamo.get().key().get("sk").s());
  }

  @Test
  void ignoresAnExpiredReceipt() {
    dynamo.reads(receipt(NOW));

    assertNull(found());
  }

  @Test
  void emitsNullWhenTheKeyWasNotUsedOnTheTask() {
    dynamo.readsNothing();

    assertNull(found());
  }
}
