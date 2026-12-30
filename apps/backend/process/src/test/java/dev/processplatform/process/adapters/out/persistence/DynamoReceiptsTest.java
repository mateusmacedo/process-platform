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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.idempotency.Receipt;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class DynamoReceiptsTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private DynamoReceipts receipts;

  @BeforeEach
  void connect() {
    receipts = new DynamoReceipts(dynamo.client, TABLE, CLOCK);
  }

  private Receipt find() {
    return await(receipts.find(CONTEXT.scope(WS)));
  }

  @Test
  void answersTheDuplicatedProcessOfTheKey() {
    ProcessSummary copy = summary("p-2", "Admissão (cópia)", 1, 0);
    dynamo.reads(ReceiptItems.write(TABLE.value(), WS, CONTEXT,
        ProcessItems.definition(copy, copy.definition().revision()), NOW)
        .put().item());

    Receipt receipt = find();

    assertTrue("hash-1".equals(receipt.requestHash()));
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

  @Test
  void answersWithTheHashThatIncludesTheBodyWhenTheReceiptHasOne() {
    ProcessSummary copy = summary("p-2", "Admissão (cópia)", 1, 0);
    Map<String, AttributeValue> item = new java.util.HashMap<>(
        ReceiptItems.write(TABLE.value(), WS, CONTEXT,
            ProcessItems.definition(copy, copy.definition().revision()), NOW)
            .put().item());
    item.put("bodyHash", Attributes.text("hash-with-body"));
    dynamo.reads(item);

    Receipt receipt = find();

    assertTrue("hash-with-body".equals(receipt.requestHash()));
  }

  @Test
  void namesTheUnknownKindOfAReceipt() {
    Map<String, AttributeValue> item = new java.util.HashMap<>(
        ReceiptItems.write(TABLE.value(), WS, CONTEXT, Map.of(), NOW).put()
            .item());
    item.put("kind", Attributes.text("audit"));
    dynamo.reads(item);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> find());

    assertTrue(failure.getMessage().endsWith(": audit"), failure.getMessage());
  }
}
