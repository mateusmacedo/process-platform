package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CLOCK;
import static dev.processplatform.run.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.NONE;
import static dev.processplatform.run.persistence.MockedDynamo.NOW;
import static dev.processplatform.run.persistence.MockedDynamo.assertFails;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.run.core.application.service.MigrationBatchView;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

class DynamoMigrationReceiptsTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ReceiptScope SCOPE = new ReceiptScope("w-1/p-ana",
      new IdempotencyKey("k-1"));
  private static final MigrationPlan PLAN = new MigrationPlan(
      new MigrationPlanId("plan-1"), WORKSPACE, new ProcessRef("processo", 1),
      new ProcessRef("processo", 2), Map.of("a", "b"), new Revision(2),
      Actor.system(), NOW);
  private static final MigrationBatch BATCH = new MigrationBatch(
      new MigrationBatchId("lote-1"), PLAN.id(),
      new MigrationAnalysisId("an-1"), List.of(new RunId("r-1")),
      MigrationBatch.DEFAULT_MAX_ITEMS, 5, Actor.system(), true,
      new Revision(1), NOW);
  private static final MigrationBatchView VIEW = new MigrationBatchView(BATCH,
      List.of(new MigrationBatchView.Item(new RunId("r-1"),
          MigrationBatch.BatchItemStatus.CANCELLED, Optional.of("cancelado"),
          Optional.empty())),
      new MigrationBatch.Report(0, 0, 1, 0, 0,
          List.of(new MigrationBatch.Failure(new RunId("r-1"), "cancelado"))));

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoMigrationReceipts receipts = new DynamoMigrationReceipts(
      dynamo.client, CONFIG, CLOCK);

  private static NewReceipt receipt(Object result) {
    return new NewReceipt(SCOPE, "hash-1", result);
  }

  private PutItemRequest recorded(Object result) {
    acceptsPuts();
    await(receipts.record(receipt(result), NOW));
    return sentPut();
  }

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

  private Receipt found() {
    return await(receipts.find(SCOPE));
  }

  private Receipt readBack(Object result) {
    PutItemRequest put = recorded(result);
    dynamo.reads(put.item());
    return found();
  }

  @Test
  void readsBackThePlanOfTheReceipt() {
    Receipt receipt = readBack(PLAN);

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(PLAN, receipt.result());
  }

  @Test
  void readsBackTheBatchOfTheReceipt() {
    Receipt receipt = readBack(BATCH);

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(BATCH, receipt.result());
  }

  @Test
  void readsBackTheViewOfTheCancellation() {
    Receipt receipt = readBack(VIEW);

    assertEquals("hash-1", receipt.requestHash());
    assertEquals(VIEW, receipt.result());
  }

  @Test
  void readsWithAStrongRead() {
    dynamo.readsNothing();

    assertNull(found());
    assertTrue(dynamo.get().consistentRead());
  }

  @Test
  void treatsAnExpiredReceiptAsAbsent() {
    PutItemRequest put = recorded(PLAN);
    dynamo.reads(put.item());
    DynamoMigrationReceipts later = new DynamoMigrationReceipts(dynamo.client,
        CONFIG, java.time.Clock.offset(CLOCK, Receipts.DEFAULT_LIFETIME));

    assertNull(await(later.find(SCOPE)));
  }

  @Test
  void recordsOnlyWhenTheKeyIsAbsentOrExpired() {
    PutItemRequest put = recorded(PLAN);

    assertEquals("run-test", put.tableName());
    assertTrue(put.conditionExpression().contains("#expiresAt <= :now"),
        put.conditionExpression());
    assertEquals(String.valueOf(NOW.getEpochSecond()),
        put.expressionAttributeValues().get(":now").n());
    assertEquals(
        String.valueOf(NOW.plus(Receipts.DEFAULT_LIFETIME).getEpochSecond()),
        put.item().get("expiresAt").n());
  }

  @Test
  void refusesToRecordOverAValidReceipt() {
    refusesPuts();

    assertEquals("conflict",
        assertFails(receipts.record(receipt(PLAN), NOW)).code().value());
  }

  @Test
  void completesOnlyTheReceiptOfTheSameRequest() {
    acceptsPuts();

    await(receipts.complete(receipt(VIEW), NOW));

    PutItemRequest put = sentPut();
    assertEquals("requestHash = :hash", put.conditionExpression());
    assertEquals("hash-1", put.expressionAttributeValues().get(":hash").s());
  }

  @Test
  void refusesToCompleteTheReceiptOfAnotherRequest() {
    refusesPuts();

    assertEquals("conflict",
        assertFails(receipts.complete(receipt(VIEW), NOW)).code().value());
  }

  @Test
  void savesThePlanAndItsReceiptInOneTransaction() {
    dynamo.acceptsWrites();

    await(new DynamoMigrationPlans(dynamo.client, CONFIG).save(WORKSPACE, PLAN,
        receipt(PLAN), NOW));

    List<Put> puts = dynamo.puts();
    assertEquals(2, puts.size());
    assertEquals("hash-1", puts.get(1).item().get("requestHash").s());
    assertTrue(
        puts.get(1).conditionExpression().contains("#expiresAt <= :now"));
  }

  @Test
  void savesTheBatchAndItsReceiptInOneTransaction() {
    dynamo.acceptsWrites();

    await(new DynamoMigrationBatches(dynamo.client, CONFIG).save(WORKSPACE,
        BATCH, receipt(BATCH), NOW));

    assertEquals(2, dynamo.puts().size());
  }

  @Test
  void turnsACancelledTransactionIntoAConflict() {
    dynamo.refusesWrites(canceled(NONE, CONDITION_FAILED));
    DynamoMigrationPlans plans = new DynamoMigrationPlans(dynamo.client,
        CONFIG);

    assertEquals("conflict",
        assertFails(plans.save(WORKSPACE, PLAN, receipt(PLAN), NOW)).code()
            .value());
  }

  @Test
  void namesTheUnknownKindOfAReceipt() {
    Map<String, AttributeValue> item = new java.util.HashMap<>(
        recorded(VIEW).item());
    item.put("outcome", AttributeValue.fromS("audit"));
    dynamo.reads(item);

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        () -> found());

    assertTrue(failure.getMessage().endsWith(": audit"), failure.getMessage());
  }
}
