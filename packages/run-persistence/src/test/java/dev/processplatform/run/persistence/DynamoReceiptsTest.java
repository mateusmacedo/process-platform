package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.ANA;
import static dev.processplatform.run.persistence.RunSamples.RUN;
import static dev.processplatform.run.persistence.RunSamples.STORED;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.IdempotencyKey;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class DynamoReceiptsTest {

  private static final IdempotencyKey KEY = new IdempotencyKey("k-pause");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoReceipts receipts = new DynamoReceipts(dynamo.client,
      MockedDynamo.CONFIG, MockedDynamo.CLOCK);

  private static Map<String, AttributeValue> receipt(Instant expiresAt) {
    return ReceiptItem.of(WORKSPACE, RUN,
        RunSamples.context(ANA, "k-pause"), Outcome.CREATED,
        RunItem.of(WORKSPACE, RunSamples.activeRun(), STORED), expiresAt);
  }

  private Receipt found() {
    return await(receipts.find(WORKSPACE, ANA, KEY, RUN));
  }

  @Test
  void readsTheReceiptOfTheKeyOnTheRunWithAStrongRead() {
    dynamo.reads(receipt(NOW.plusSeconds(1)));

    Receipt receipt = found();

    assertEquals("hash-k-pause", receipt.requestHash());
    assertEquals(Outcome.CREATED, receipt.outcome());
    assertEquals(RunSamples.revised(RunSamples.activeRun(), STORED),
        receipt.result());
    assertTrue(dynamo.get().consistentRead());
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#k-pause",
        dynamo.get().key().get("pk").s());
    assertEquals("RUN#r-1", dynamo.get().key().get("sk").s());
  }

  @Test
  void ignoresAnExpiredReceipt() {
    dynamo.reads(receipt(NOW));

    assertNull(found());
  }

  @Test
  void emitsNullWhenTheKeyWasNotUsedOnTheRun() {
    dynamo.readsNothing();

    assertNull(found());
  }
}
