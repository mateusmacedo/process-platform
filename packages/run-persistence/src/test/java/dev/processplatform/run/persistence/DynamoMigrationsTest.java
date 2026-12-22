package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationBlock;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoMigrationsTest {

  private static final Instant AT = Instant.parse("2026-12-19T10:00:00Z");
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final RunId OLD = new RunId("r-1");
  private static final RunId NEW = new RunId("r-2");

  private final MockedDynamo dynamo = new MockedDynamo();

  @Test
  void aPlanIsNotFoundWhenItsItemIsMissing() {
    dynamo.readsNothing();

    assertEquals(Optional.empty(), await(plans().find(WORKSPACE, PLAN)));
  }

  @Test
  void aPlanIsReadBackFromItsItem() {
    dynamo.reads(MigrationItems.planImage(WORKSPACE, plan(new Revision(1))));

    assertEquals(Optional.of(plan(new Revision(1))),
        await(plans().find(WORKSPACE, PLAN)));
  }

  @Test
  void aNewPlanIsCreatedWhenItsRevisionIsZero() {
    acceptsPuts();

    assertEquals(plan(new Revision(0)),
        await(plans().save(WORKSPACE, plan(new Revision(0)))));
  }

  @Test
  void aStaleRevisionOfThePlanIsRefused() {
    refusesPuts();

    assertThrows(RunError.class,
        () -> await(plans().save(WORKSPACE, plan(new Revision(3)))));
  }

  @Test
  void aRecordIsReadBackFromItsItem() {
    MigrationRecord migrationRecord = migrationRecord(OLD,
        MigrationStage.REQUESTED);
    dynamo.reads(MigrationItems.recordImage(WORKSPACE, migrationRecord));

    assertEquals(Optional.of(migrationRecord),
        await(records().find(WORKSPACE, PLAN, OLD)));
  }

  @Test
  void aRecordIsNotFoundWhenItsItemIsMissing() {
    dynamo.readsNothing();

    assertEquals(Optional.empty(),
        await(records().find(WORKSPACE, PLAN, OLD)));
  }

  @Test
  void aRecordIsWrittenOverItsPreviousRevision() {
    acceptsPuts();
    MigrationRecord migrationRecord = new MigrationRecord(PLAN,
        Optional.empty(), OLD,
        NEW, MigrationStage.PAUSING, Optional.empty(), false, Actor.system(),
        Optional.empty(), new Revision(2), AT, AT);

    assertEquals(migrationRecord,
        await(records().save(WORKSPACE, migrationRecord)));
  }

  @Test
  void aStaleRecordIsRefused() {
    refusesPuts();

    assertThrows(RunError.class, () -> await(
        records().save(WORKSPACE,
            migrationRecord(OLD, MigrationStage.PREPARED))));
  }

  @Test
  void theOpenRecordsOfAPlanAreListedAcrossPages() {
    MigrationRecord open = migrationRecord(OLD, MigrationStage.PREPARED);
    MigrationRecord done = migrationRecord(new RunId("r-3"),
        MigrationStage.DONE);
    Map<String, AttributeValue> doneItem = MigrationItems.recordImage(
        WORKSPACE, done);
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(doneItem)).lastEvaluatedKey(doneItem).build()))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(MigrationItems.recordImage(WORKSPACE, open)))
            .build()));

    assertEquals(List.of(open),
        await(records().listUnfinished(WORKSPACE, PLAN)));
  }

  @Test
  void theOpenRecordsOfEveryPlanAreListedFromTheOpenIndex() {
    MigrationRecord open = migrationRecord(OLD, MigrationStage.PREPARED);
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(QueryResponse.builder()
            .items(List.of(MigrationItems.recordImage(WORKSPACE, open)))
            .build()));

    assertEquals(List.of(new OpenMigration(WORKSPACE, open)),
        await(records().listOpen()));
  }

  @Test
  void aBatchIsReadBackAndWritten() {
    MigrationBatch batch = new MigrationBatch(new MigrationBatchId("lote-1"),
        PLAN, new MigrationAnalysisId("an-1"), List.of(OLD),
        MigrationBatch.DEFAULT_MAX_ITEMS, 5, Actor.system(),
        false, new Revision(1),
        Instant.parse("2026-12-19T12:00:00Z"));
    dynamo.reads(MigrationItems.batchImage(WORKSPACE, batch));
    DynamoMigrationBatches batches = new DynamoMigrationBatches(dynamo.client,
        MockedDynamo.CONFIG);

    assertEquals(Optional.of(batch),
        await(batches.find(WORKSPACE, new MigrationBatchId("lote-1"))));
    acceptsPuts();
    assertEquals(batch, await(batches.save(WORKSPACE, batch)));
  }

  @Test
  void anAnalysisIsReadBackWithItsEntriesAndVerdicts() {
    MigrationAnalysis analysis = analysis(new Revision(0));
    queryReturns(List.of(MigrationItems.analysisImage(WORKSPACE, analysis),
        MigrationItems.entryImage(WORKSPACE, analysis.id(),
            analysis.entries().get(0))));

    assertEquals(Optional.of(analysis),
        await(analyses().find(WORKSPACE, analysis.id())));
  }

  @Test
  void aMissingAnalysisIsNotFound() {
    queryReturns(List.of());

    assertEquals(Optional.empty(), await(analyses().find(WORKSPACE,
        new MigrationAnalysisId("analise-1"))));
  }

  @Test
  void anAnalysisIsWrittenWithItsHeaderAndEachEntry() {
    acceptsPuts();
    MigrationAnalysis analysis = analysis(new Revision(0));

    assertEquals(analysis, await(analyses().save(WORKSPACE, analysis)));
  }

  @Test
  void aStaleAnalysisHeaderIsRefusedBeforeItsEntriesAreWritten() {
    refusesPuts();

    assertThrows(RunError.class, () -> await(
        analyses().save(WORKSPACE, analysis(new Revision(4)))));
  }

  private DynamoMigrationPlans plans() {
    return new DynamoMigrationPlans(dynamo.client, MockedDynamo.CONFIG);
  }

  private DynamoMigrationRecords records() {
    return new DynamoMigrationRecords(dynamo.client, MockedDynamo.CONFIG);
  }

  private DynamoMigrationAnalyses analyses() {
    return new DynamoMigrationAnalyses(dynamo.client, MockedDynamo.CONFIG);
  }

  private void acceptsPuts() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
  }

  private void refusesPuts() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(ConditionalCheckFailedException
            .builder().message("revisão antiga").build()));
  }

  private void queryReturns(List<Map<String, AttributeValue>> items) {
    when(dynamo.client.query(any(QueryRequest.class))).thenReturn(
        CompletableFuture.completedFuture(
            QueryResponse.builder().items(items).build()));
  }

  private static MigrationPlan plan(Revision revision) {
    return new MigrationPlan(PLAN, WORKSPACE, new ProcessRef("processo", 1),
        new ProcessRef("processo", 2), Map.of("n1", "n1b"), revision,
        Actor.system(), AT);
  }

  private static MigrationRecord migrationRecord(RunId run,
      MigrationStage stage) {
    return new MigrationRecord(PLAN, Optional.empty(), run, NEW, stage,
        Optional.empty(), false, Actor.system(), Optional.empty(),
        new Revision(1), AT, AT);
  }

  private static MigrationAnalysis analysis(Revision revision) {
    return new MigrationAnalysis(new MigrationAnalysisId("analise-1"), PLAN,
        MigrationAnalysis.Status.DONE,
        List.of(new MigrationAnalysis.Entry(OLD, new Revision(3),
            new RunMigrationVerdict.NotMigratable(
                List.of(MigrationBlock.INCIDENT_OPEN)))),
        revision, AT);
  }
}
