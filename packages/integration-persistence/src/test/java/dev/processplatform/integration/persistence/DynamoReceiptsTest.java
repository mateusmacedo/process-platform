package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.ACTOR;
import static dev.processplatform.integration.core.application.service.Scenario.KEY;
import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static dev.processplatform.integration.core.application.service.Scenario.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;

class DynamoReceiptsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoReceipts receipts = new DynamoReceipts(dynamo.client,
      new TableName("integ"));
  private final IdempotencyReceipt receipt = IdempotencyReceipt.of(WORKSPACE,
      ACTOR, KEY, "fingerprint", "sub-1", NOW);

  @Test
  void aMissingReceiptIsNull() {
    dynamo.noItem();

    assertNull(receipts.find(WORKSPACE, ACTOR, KEY, NOW)
        .await().indefinitely());
  }

  @Test
  void aLiveReceiptIsReturned() {
    dynamo.item(WebhookItems.receipt(receipt));

    assertEquals(receipt, receipts.find(WORKSPACE, ACTOR, KEY,
        NOW.minus(Duration.ofMinutes(1))).await().indefinitely());
  }

  /** WHY: o TTL do DynamoDB apaga com atraso; o recibo vencido não vale. */
  @Test
  void anExpiredReceiptIsIgnoredBeforeTtlRemovesIt() {
    dynamo.item(WebhookItems.receipt(receipt));

    assertNull(receipts.find(WORKSPACE, ACTOR, KEY,
        receipt.expiresAt().plusSeconds(1)).await().indefinitely());
  }
}
