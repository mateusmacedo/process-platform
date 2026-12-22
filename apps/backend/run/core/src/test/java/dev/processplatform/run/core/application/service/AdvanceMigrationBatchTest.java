package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunSamples;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationBlock;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceId;

class AdvanceMigrationBatchTest {

  private static final WorkspaceId WORKSPACE = RunSamples.WORKSPACE;
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final MigrationBatchId BATCH = new MigrationBatchId("batch-1");
  private static final MigrationAnalysisId ANALYSIS = new MigrationAnalysisId(
      "analysis-1");
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");
  private static final List<RunId> RUNS = List.of(new RunId("r-1"),
      new RunId("r-2"), new RunId("r-3"), new RunId("r-4"));

  private InMemoryMigrationBatches batches;
  private InMemoryMigrationRecords records;
  private InMemoryMigrationAnalyses analyses;
  private InMemoryMigrationRequests requests;
  private AdvanceMigrationBatch advance;

  @BeforeEach
  void setUp() {
    batches = new InMemoryMigrationBatches();
    records = new InMemoryMigrationRecords();
    analyses = new InMemoryMigrationAnalyses();
    requests = new InMemoryMigrationRequests(analyses, batches, records);
    advance = new AdvanceMigrationBatch(batches, records, analyses, requests,
        Clock.fixed(AT, ZoneOffset.UTC));
    analyses.save(WORKSPACE, analysedRuns()).await().indefinitely();
  }

  @Test
  void aRequestedItemCountsAsInFlightSoNothingIsSent() {
    saveBatch(2);
    saveRecord(RUNS.get(0));
    saveRecord(RUNS.get(1));

    advance();

    assertEquals(List.of(), requests.sent());
    assertFalse(records.find(WORKSPACE, PLAN, RUNS.get(2)).await()
        .indefinitely().isPresent());
  }

  @Test
  void theNextFreeSlotTakesTheNextRunInBatchOrder() {
    saveBatch(2);
    finish(RUNS.get(0));
    saveRecord(RUNS.get(1));

    advance();

    assertEquals(List.of(RUNS.get(2)), requests.sent());
    assertTrue(records.find(WORKSPACE, PLAN, RUNS.get(2)).await()
        .indefinitely().isPresent());
  }

  @Test
  void aSecondAdvanceWithTheSameStateDoesNotEnqueueAgain() {
    saveBatch(2);
    finish(RUNS.get(0));
    saveRecord(RUNS.get(1));

    advance();
    advance();

    assertEquals(List.of(RUNS.get(2)), requests.sent());
  }

  @Test
  void aCancelledBatchEnqueuesNothing() {
    MigrationBatch batch = saveBatch(2);
    batches.save(WORKSPACE, batch.cancel(batch.revision())).await()
        .indefinitely();

    advance();

    assertEquals(List.of(), requests.sent());
  }

  private void advance() {
    advance.execute(WORKSPACE, BATCH, "correlation-1").await().indefinitely();
  }

  private MigrationBatch saveBatch(int maxInFlight) {
    MigrationBatch batch = MigrationBatch.create(BATCH, PLAN, ANALYSIS, RUNS,
        RUNS.size(), maxInFlight, Actor.system(), AT);
    return batches.save(WORKSPACE, batch).await().indefinitely();
  }

  private MigrationRecord saveRecord(RunId run) {
    MigrationRecord migrationRecord = MigrationRecord.request(PLAN,
        Optional.of(BATCH),
        run, MigrationIds.newRun(BATCH, run), false, Actor.system(), AT,
        Optional.of(new Revision(1)));
    return records.save(WORKSPACE, migrationRecord).await().indefinitely();
  }

  private void finish(RunId run) {
    MigrationRecord migrationRecord = saveRecord(run);
    records
        .save(WORKSPACE,
            migrationRecord.end(MigrationStage.ABORTED, "finished", AT))
        .await().indefinitely();
  }

  private static MigrationAnalysis analysedRuns() {
    List<MigrationAnalysis.Entry> entries = RUNS.stream()
        .map(run -> new MigrationAnalysis.Entry(run, new Revision(1),
            new RunMigrationVerdict.NotMigratable(
                List.of(MigrationBlock.RUN_NOT_PAUSED))))
        .toList();
    return MigrationAnalysis.start(ANALYSIS, PLAN, AT).finish(entries,
        Optional.empty(), AT);
  }
}
