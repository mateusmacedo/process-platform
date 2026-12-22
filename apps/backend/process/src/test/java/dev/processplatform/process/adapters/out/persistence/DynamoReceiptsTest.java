package dev.processplatform.process.adapters.out.persistence;

import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONTEXT;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.NOW;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.TABLE;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.WS;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.await;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.summary;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.port.out.Receipt;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class DynamoReceiptsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private DynamoReceipts receipts;

  @BeforeEach
  void connect() {
    receipts = new DynamoReceipts(dynamo.client, TABLE, CLOCK);
  }

  private Receipt find() {
    return await(receipts.find(WS, CONTEXT.actor(), CONTEXT.key()));
  }

  @Test
  void answersTheDuplicatedProcessOfTheKey() {
    ProcessSummary copy = summary("p-2", "Admissão (cópia)", 1, 0);
    dynamo.reads(ReceiptItems.write(TABLE.value(), WS, CONTEXT,
        ProcessItems.definition(copy, copy.definition().revision()), NOW)
        .put().item());

    Receipt receipt = find();

    assertTrue(receipt.answers("hash-1"));
    assertEquals(copy, receipt.result(ProcessSummary.class));
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void answersNullForAKeyNeverUsed() {
    dynamo.reads(null);

    assertNull(find());
  }

  @Test
  void ignoresAReceiptThatAlreadyExpired() {
    Map<String, AttributeValue> expired = new java.util.HashMap<>(
        ReceiptItems.write(TABLE.value(), WS, CONTEXT, Map.of(), NOW).put()
            .item());
    expired.put(ReceiptItems.EXPIRES_AT, Attributes
        .number(NOW.minus(Duration.ofSeconds(1)).getEpochSecond()));
    dynamo.reads(expired);

    assertNull(find());
  }
}
