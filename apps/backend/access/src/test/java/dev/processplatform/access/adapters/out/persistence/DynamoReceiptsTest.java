package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.outbox.IdempotencyRecord;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ProvisionedThroughputExceededException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionConflictException;

class DynamoReceiptsTest {

  private static final ReceiptScope SCOPE = new ReceiptScope("p-ana",
      new IdempotencyKey("key-1"));
  private static final Role READER = new Role(new RoleId("r-1"), "Leitura",
      Set.of(Permission.BOARDS_READ), 0);
  private static final NewReceipt RECEIPT = new NewReceipt(SCOPE, "hash-1",
      READER);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoReceipts receipts = new DynamoReceipts(dynamo.enhanced,
      MockedDynamo.CONFIG);

  @Test
  void findsNothingWithoutAReceipt() {
    dynamo.reads(Map.of());

    assertNull(await(receipts.find(SCOPE)));
  }

  @Test
  void readsTheReceiptOfThePersonAndKeyWithStrongConsistency() {
    dynamo.reads(Map.of());

    await(receipts.find(SCOPE));

    GetItemRequest sent = dynamo.itemRead();
    assertTrue(sent.consistentRead());
    assertEquals(AttributeValue.fromS("RECEIPT#p-ana"), sent.key().get("pk"));
    assertEquals(AttributeValue.fromS("KEY#key-1"), sent.key().get("sk"));
  }

  @Test
  void answersTheHashAndTheStoredResult() {
    dynamo.reads(stored(Instant.now()));

    Receipt found = await(receipts.find(SCOPE));

    assertEquals("hash-1", found.requestHash());
    assertEquals(READER, found.result(Role.class));
  }

  @Test
  void saysWhichFieldTheStoredReceiptLacks() {
    Map<String, AttributeValue> withoutTheName = Map.of("id",
        AttributeValue.fromS("r-1"));

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> ReceiptImages.result("role", withoutTheName));

    assertEquals("Recibo sem o campo: name", failure.getMessage());
  }

  @Test
  void refusesAReceiptWhoseResultWasNotStored() {
    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> ReceiptImages.result("role", null));

    assertEquals("Recibo sem o resultado: role", failure.getMessage());
  }

  @Test
  void ignoresTheExpiredReceiptThatTheTableStillHolds() {
    dynamo.reads(stored(Instant.now().minus(Duration.ofHours(25))));

    assertNull(await(receipts.find(SCOPE)));
  }

  @Test
  void writesTheReceiptForADayOnlyOverNothingOrAnExpiredOne() {
    dynamo.acceptsWrites();
    long before = Instant.now().plus(Duration.ofHours(24)).getEpochSecond();

    await(receipts.save(RECEIPT));

    long after = Instant.now().plus(Duration.ofHours(24)).getEpochSecond();
    PutItemRequest sent = dynamo.put();
    assertEquals(IdempotencyRecord.ABSENT_OR_EXPIRED,
        sent.conditionExpression());
    long expiresAt = Long.parseLong(sent.item().get("expiresAt").n());
    assertTrue(before <= expiresAt && expiresAt <= after,
        "expires in one day: " + expiresAt);
  }

  @Test
  void readsARefusedWriteAsAnotherAttempt() {
    dynamo.refusesWrites(
        ConditionalCheckFailedException.builder().message("taken").build());

    var attempt = receipts.save(RECEIPT);

    assertThrows(ReceiptContended.class, () -> await(attempt));
  }

  @Test
  void readsADisputedWriteAsAnotherAttempt() {
    dynamo.refusesWrites(
        TransactionConflictException.builder().message("busy").build());

    var attempt = receipts.save(RECEIPT);

    assertThrows(ReceiptContended.class, () -> await(attempt));
  }

  @Test
  void keepsTheOtherFailuresOfTheWrite() {
    dynamo.refusesWrites(ProvisionedThroughputExceededException.builder()
        .message("slow down").build());

    var attempt = receipts.save(RECEIPT);

    assertThrows(ProvisionedThroughputExceededException.class,
        () -> await(attempt));
  }

  private static Map<String, AttributeValue> stored(Instant writtenAt) {
    return ReceiptWrites.document(RECEIPT, writtenAt).toMap();
  }
}
