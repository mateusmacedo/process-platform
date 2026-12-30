package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.task.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.task.persistence.MockedDynamo.NOW;
import static dev.processplatform.task.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.idempotency.ConcealedRequest;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.task.core.application.service.CheckTaskField;
import dev.processplatform.process.graph.domain.model.FieldVerdict;
import dev.processplatform.task.core.domain.port.out.FieldCheckReceipts;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

class DynamoFieldCheckReceiptsTest {

  private static final String RAW_KEY = "raw-key-9f2c1d7a";
  private static final String RAW_HASH = "raw-request-hash-4b8e";
  private static final ReceiptScope SCOPE = new ReceiptScope("w-1/p-ana",
      new IdempotencyKey("k-check"));
  private static final CheckTaskField.Verdict REFUSED = new CheckTaskField.Verdict(
      FieldVerdict.REFUSED, Optional.of("CNPJ não encontrado"));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoFieldCheckReceipts receipts = new DynamoFieldCheckReceipts(
      dynamo.client, CONFIG, CLOCK);

  private void acceptsPuts() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
  }

  private void refusesPuts() {
    when(dynamo.client.putItem(any(PutItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("no").build()));
  }

  private PutItemRequest sentPut() {
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client).putItem(sent.capture());
    return sent.getValue();
  }

  private DeleteItemRequest sentDelete() {
    ArgumentCaptor<DeleteItemRequest> sent = ArgumentCaptor
        .forClass(DeleteItemRequest.class);
    verify(dynamo.client).deleteItem(sent.capture());
    return sent.getValue();
  }

  private PutItemRequest reservation() {
    acceptsPuts();
    await(receipts.reserve(SCOPE, "hash-1", NOW));
    return sentPut();
  }

  private PutItemRequest completed(CheckTaskField.Verdict verdict) {
    acceptsPuts();
    await(receipts.complete(new NewReceipt(SCOPE, "hash-1", verdict), NOW));
    return sentPut();
  }

  private Receipt found(DynamoFieldCheckReceipts from) {
    return await(from.find(SCOPE));
  }

  private Receipt found() {
    return found(receipts);
  }

  private DynamoFieldCheckReceipts at(Duration later) {
    return new DynamoFieldCheckReceipts(dynamo.client, CONFIG,
        Clock.offset(CLOCK, later));
  }

  @Test
  void reservesOnlyWhenTheKeyIsAbsentOrExpired() {
    PutItemRequest put = reservation();

    assertEquals("reserved", put.item().get("outcome").s());
    assertEquals("hash-1", put.item().get("requestHash").s());
    assertTrue(put.conditionExpression().contains("#expiresAt <= :now"),
        put.conditionExpression());
    assertEquals(
        String.valueOf(NOW.plus(FieldCheckReceipts.RESERVATION_LIFETIME)
            .getEpochSecond()),
        put.item().get("expiresAt").n());
  }

  @Test
  void saysWhetherTheReservationWasTaken() {
    acceptsPuts();
    assertTrue(await(receipts.reserve(SCOPE, "hash-1", NOW)));

    refusesPuts();
    assertFalse(await(receipts.reserve(SCOPE, "hash-1", NOW)));
  }

  @Test
  void readsAReservationAsInProgress() {
    dynamo.reads(reservation().item());

    Receipt receipt = found(receipts);

    assertInstanceOf(FieldCheckReceipts.InProgress.class, receipt.result());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void treatsAnExpiredReservationAsAbsent() {
    dynamo.reads(reservation().item());

    assertNull(found(at(FieldCheckReceipts.RESERVATION_LIFETIME)));
  }

  @Test
  void refusesAVerdictReceiptThatLostItsImage() {
    Map<String, AttributeValue> corrupted = new java.util.HashMap<>(
        completed(REFUSED).item());
    corrupted.remove("result");
    dynamo.reads(corrupted);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        this::found);

    assertTrue(failure.getMessage().contains("imagem do recurso"),
        failure.getMessage());
  }

  @Test
  void readsBackTheVerdictAndItsMessage() {
    dynamo.reads(completed(REFUSED).item());

    Receipt receipt = found(receipts);

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(REFUSED, receipt.result());
  }

  @Test
  void keepsTheVerdictWithoutMessage() {
    CheckTaskField.Verdict accepted = new CheckTaskField.Verdict(
        FieldVerdict.ACCEPTED, Optional.empty());
    dynamo.reads(completed(accepted).item());

    assertEquals(accepted, found(receipts).result());
  }

  @Test
  void keepsTheVerdictForTheDefaultLifetimeUnderTheSameRequest() {
    PutItemRequest put = completed(REFUSED);

    assertEquals(
        String.valueOf(NOW.plus(Receipts.DEFAULT_LIFETIME).getEpochSecond()),
        put.item().get("expiresAt").n());
    assertEquals("requestHash = :hash", put.conditionExpression());
    assertEquals("hash-1", put.expressionAttributeValues().get(":hash").s());
  }

  @Test
  void treatsAnExpiredVerdictAsAbsent() {
    dynamo.reads(completed(REFUSED).item());

    assertNull(found(at(Receipts.DEFAULT_LIFETIME)));
  }

  @Test
  void answersTheVerdictWhenTheExpiredReservationWentToAnotherRequest() {
    refusesPuts();

    assertNull(
        await(
            receipts.complete(new NewReceipt(SCOPE, "hash-1", REFUSED), NOW)));
  }

  @Test
  void releasesOnlyTheReservationOfTheSameRequest() {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class))).thenReturn(
        CompletableFuture
            .completedFuture(DeleteItemResponse.builder().build()));

    await(receipts.release(SCOPE, "hash-1"));

    DeleteItemRequest delete = sentDelete();
    assertEquals("requestHash = :hash AND #outcome = :reserved",
        delete.conditionExpression());
    assertEquals("hash-1",
        delete.expressionAttributeValues().get(":hash").s());
    assertEquals("reserved",
        delete.expressionAttributeValues().get(":reserved").s());
  }

  @Test
  void ignoresTheReleaseOfAReservationThatIsNoLongerThere() {
    when(dynamo.client.deleteItem(any(DeleteItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("no").build()));

    assertNull(await(receipts.release(SCOPE, "hash-1")));
  }

  @Test
  void keepsNeitherTheSentKeyNorTheRequestHashOfAConcealedRequest() {
    ConcealedRequest concealed = ConcealedRequest
        .of(new IdempotencyKey(RAW_KEY), RAW_HASH);
    ReceiptScope scope = new ReceiptScope("w-1/p-ana", concealed.key());
    acceptsPuts();

    await(receipts.complete(
        new NewReceipt(scope, concealed.requestHash(), REFUSED), NOW));

    String item = sentPut().item().toString();
    assertFalse(item.contains(RAW_KEY), item);
    assertFalse(item.contains(RAW_HASH), item);
  }

  @Test
  void namesTheUnknownKindOfAReceipt() {
    Map<String, AttributeValue> item = new java.util.HashMap<>(
        reservation().item());
    item.put("outcome", AttributeValue.fromS("audit"));
    dynamo.reads(item);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> found(receipts));

    assertTrue(failure.getMessage().endsWith(": audit"), failure.getMessage());
  }
}
