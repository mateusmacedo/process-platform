package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.MigrationBatch.BatchItemStatus;

class MigrationBatchTest {

  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final MigrationBatchId BATCH = new MigrationBatchId("b-1");
  private static final Actor ANA = Actor.system();
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");

  private static List<RunId> runs(int count) {
    return IntStream.rangeClosed(1, count)
        .mapToObj(i -> new RunId("r-" + i)).toList();
  }

  private static MigrationBatch batch(int count, int maxInFlight) {
    return MigrationBatch.create(BATCH, PLAN, new MigrationAnalysisId("an-1"),
        runs(count),
        MigrationBatch.DEFAULT_MAX_ITEMS, maxInFlight, ANA, AT);
  }

  private static MigrationRecord recordAt(RunId run, MigrationStage stage,
      String reason) {
    return new MigrationRecord(PLAN, Optional.of(BATCH), run,
        new RunId(run.value() + "-n"), stage, Optional.empty(), false, ANA,
        Optional.ofNullable(reason), new Revision(1), AT, AT);
  }

  @Test
  void aNewBatchIsNotCancelledAndHasNoSavedRevision() {
    MigrationBatch created = batch(3, 2);

    assertFalse(created.cancelled());
    assertEquals(Revision.unsaved(), created.revision());
    assertEquals(runs(3), created.runs());
  }

  @Test
  void cancelBumpsTheRevisionWhenTheReadRevisionIsCurrent() {
    MigrationBatch created = batch(2, 2);

    MigrationBatch cancelled = created.cancel(created.revision());

    assertTrue(cancelled.cancelled());
    assertEquals(created.revision().next(), cancelled.revision());
  }

  @Test
  void cancelRefusesAStaleRevision() {
    MigrationBatch created = batch(2, 2);
    MigrationBatch cancelled = created.cancel(created.revision());

    Revision stale = created.revision();
    assertThrows(MigrationError.class, () -> cancelled.cancel(stale));
  }

  @Test
  void cancelTwiceKeepsTheSameBatch() {
    MigrationBatch cancelled = batch(2, 2).cancel(Revision.unsaved());

    assertSame(cancelled, cancelled.cancel(cancelled.revision()));
  }

  @Test
  void refusesDuplicateRunsInOneBatch() {
    MigrationAnalysisId analysis = new MigrationAnalysisId("an-1");
    List<RunId> repeated = List.of(new RunId("r-1"), new RunId("r-1"));
    assertThrows(MigrationError.class, () -> MigrationBatch.create(BATCH, PLAN,
        analysis, repeated, 5, 2, ANA, AT));
  }

  @Test
  void refusesMoreRunsThanTheBatchLimit() {
    MigrationAnalysisId analysis = new MigrationAnalysisId("an-1");
    List<RunId> aboveTheLimit = runs(3);
    assertThrows(MigrationError.class, () -> MigrationBatch.create(BATCH, PLAN,
        analysis, aboveTheLimit, 2, 2, ANA, AT));
  }

  @Test
  void refusesAnInFlightLimitAboveTheAbsoluteMaximum() {
    assertThrows(MigrationError.class, () -> batch(3,
        MigrationBatch.ABSOLUTE_MAX_IN_FLIGHT + 1));
  }

  @Test
  void anItemWithoutRecordIsPendingUntilTheBatchIsCancelled() {
    MigrationBatch created = batch(1, 1);

    assertEquals(BatchItemStatus.PENDING, created.statusOf(Optional.empty()));
    assertEquals(BatchItemStatus.CANCELLED,
        created.cancel(created.revision()).statusOf(Optional.empty()));
  }

  @Test
  void aRequestedRecordIsPendingAndAFinishedOneReadsItsOutcome() {
    MigrationBatch created = batch(1, 1);

    assertEquals(BatchItemStatus.PENDING, created.statusOf(Optional.of(
        recordAt(new RunId("r-1"), MigrationStage.REQUESTED, null))));
    assertEquals(BatchItemStatus.DONE, created.statusOf(Optional.of(
        recordAt(new RunId("r-1"), MigrationStage.DONE, null))));
    assertEquals(BatchItemStatus.FAILED, created.statusOf(Optional.of(
        recordAt(new RunId("r-1"), MigrationStage.FAILED, "recusada"))));
  }

  @Test
  void aRecordAbortedByTheBatchCancelReadsAsCancelled() {
    MigrationBatch created = batch(1, 1);

    assertEquals(BatchItemStatus.CANCELLED, created.statusOf(Optional.of(
        recordAt(new RunId("r-1"), MigrationStage.ABORTED,
            MigrationBatch.CANCELLED_REASON))));
    assertEquals(BatchItemStatus.FAILED, created.statusOf(Optional.of(
        recordAt(new RunId("r-1"), MigrationStage.ABORTED, "outro"))));
  }

  @Test
  void aRecordInProgressReadsAsInProgress() {
    assertEquals(BatchItemStatus.IN_PROGRESS, batch(1, 1).statusOf(Optional.of(
        recordAt(new RunId("r-1"), MigrationStage.PREPARED, null))));
  }
}
