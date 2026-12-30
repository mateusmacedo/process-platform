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
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.ANA;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.assertFails;
import static dev.processplatform.process.adapters.out.persistence.MockedDynamo.canceled;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSettings;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.RecipientDomains;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;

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

    assertEquals("hash-1", receipt.requestHash());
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

    assertEquals("hash-with-body", receipt.requestHash());
  }

  @Test
  void namesTheUnknownKindOfAReceipt() {
    Map<String, AttributeValue> item = new java.util.HashMap<>(
        ReceiptItems.write(TABLE.value(), WS, CONTEXT, Map.of(), NOW).put()
            .item());
    item.put("kind", Attributes.text("audit"));
    dynamo.reads(item);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        this::find);

    assertTrue(failure.getMessage().endsWith(": audit"), failure.getMessage());
  }

  private Receipt savedAndReadBack(Object result) {
    dynamo.acceptsWrites();
    await(receipts.save(WS, CONTEXT, result));
    dynamo.reads(dynamo.transaction().transactItems().get(0).put().item());
    return find();
  }

  @Test
  void answersTheRepetitionWithTheConnectionTheCommandSaved() {
    Connection connection = Connection.create(new ConnectionId("c-1"), WS,
        new ConnectionSettings("Pedidos", ConnectionType.HTTP,
            "https://api.example.com", 5, "Idempotency-Key", "Authorization",
            60, RecipientDomains.none()),
        true, NOW);

    Receipt receipt = savedAndReadBack(connection);

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(connection, receipt.result(Connection.class));
  }

  @Test
  void answersTheRepetitionWithThePartnerTheCommandSaved() {
    Partner partner = Partner.create(new PartnerId("pt-1"), WS,
        PartnerType.ROLE, "Banco", null, PartnerExtensions.none(), NOW);

    assertEquals(partner,
        savedAndReadBack(partner).result(Partner.class));
  }

  @Test
  void answersTheRepetitionWithTheSampleSetTheCommandSaved() {
    SampleSet set = new SampleSet(new SampleSetId("s-1"), WS,
        new ProcessId("p-1"), "Caso", ANA, NOW, 1);

    assertEquals(set, savedAndReadBack(set).result(SampleSet.class));
  }

  @Test
  void keepsOnlyTheHashOfACommandWithoutAResource() {
    assertEquals("hash-1", savedAndReadBack(Boolean.TRUE).requestHash());
  }

  @Test
  void answersConflictWhenAnotherRequestTookTheKeyFirst() {
    dynamo.refusesWrites(canceled(CONDITION_FAILED));

    ProcessError refused = assertFails(
        receipts.save(WS, CONTEXT, Boolean.TRUE));

    assertEquals(ProcessError.Code.CONFLICT, refused.code());
  }
}
