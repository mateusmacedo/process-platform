package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.run.core.RunError;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.core.RunSamples;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.MigrationTarget;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import dev.processplatform.run.core.domain.port.out.MigrationTargets;
import io.smallrye.mutiny.Uni;

class MigrationConductorTest {

  private static final WorkspaceId WORKSPACE = RunSamples.WORKSPACE;
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final MigrationPlanId OTHER_PLAN = new MigrationPlanId(
      "plan-2");
  private static final RunId OLD = RunSamples.RUN;
  private static final RunId NEW = new RunId("r-2");
  private static final ProcessRef TO = new ProcessRef("p-buy", 3);
  private static final PublishedVersion TARGET_VERSION = new PublishedVersion(
      TO, "Compra", true);
  private static final Duration PAUSE_TIMEOUT = Duration.ofMinutes(5);
  private static final Duration SWAP_RESEND_AFTER = Duration.ofSeconds(30);

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private InMemoryRuns runs;
  private FlakyRecords records;
  private InMemoryMigrationPlans plans;
  private FlakyEngine engine;
  private MovingClock clock;
  private RunMigrationVerdict verdict;
  private Optional<PublishedVersion> targetVersion = Optional
      .of(TARGET_VERSION);
  private MigrationConductor conductor;
  private int contexts;

  @BeforeEach
  void setUp() {
    runs = new InMemoryRuns();
    records = new FlakyRecords();
    plans = new InMemoryMigrationPlans();
    engine = new FlakyEngine();
    clock = new MovingClock(RunSamples.NOW);
    verdict = migratable();
    conductor = conductorOn(records);
    runs.put(WORKSPACE, RunSamples.activeRun());
    savePlan(PLAN);
    requestRecord(records, PLAN, Optional.empty());
  }

  @Test
  void migratesAPausedRunThroughEveryStep() {
    advance();
    assertEquals(MigrationStage.PAUSING, stage());
    assertTrue(storedRecord().pausedByMigration());
    advance();
    assertTrue(runs.get(WORKSPACE, OLD).awaits(Kind.PAUSE));

    project(new EngineState.Paused());
    advance();
    assertEquals(MigrationStage.PREPARED, stage());
    assertEquals(Optional.of(PLAN.value()),
        runs.get(WORKSPACE, OLD).migrationOwner());

    advance();
    assertEquals(MigrationStage.SWAP_REQUESTED, stage());
    assertEquals(1, countFacts("card.run-swap-requested.v1"));

    answerSwap(true);
    assertEquals(MigrationStage.SWAPPED, stage());

    advance();
    assertEquals(MigrationStage.OLD_CLOSED, stage());
    assertTrue(runs.get(WORKSPACE, OLD).isClosed());
    assertEquals(1, countFacts("run.migrated.v1"));
    assertEquals(0, countFacts("run.closed.v1"));

    advance();
    assertEquals(MigrationStage.STARTED, stage());
    assertEquals(Optional.of(OLD), runs.get(WORKSPACE, NEW).migratedFrom());

    advance();
    assertEquals(MigrationStage.DONE, stage());
    assertEquals(1, starts());
    assertEquals(1, engine.calls().stream()
        .filter(call -> call.equals("terminate r-1")).count());
  }

  @Test
  void repeatingTheStepsAfterTheSwapChangesNothing() {
    runThroughSwapAndSwapped();
    chain();
    chain();
    advance();

    assertEquals(MigrationStage.DONE, stage());
    assertEquals(1, starts());
    assertEquals(1, countFacts("run.migrated.v1"));
    assertEquals(1, runs.all(WORKSPACE).stream()
        .filter(run -> run.id().equals(NEW)).count());
  }

  @Test
  void aRefusalAfterAResendStillReleasesTheMigrationRequest() {
    runThroughSwapRequested();
    clock.advance(SWAP_RESEND_AFTER.plusSeconds(1));
    advance();
    assertEquals(2, countFacts("card.run-swap-requested.v1"));

    answerSwap(false, "milestones_unmapped");

    assertEquals(MigrationStage.ABORTED, stage());
    assertFalse(runs.get(WORKSPACE, OLD).awaits(Kind.MIGRATE));
    assertTrue(runs.get(WORKSPACE, OLD).awaits(Kind.RESUME));
  }

  @Test
  void aSwapReplyThatArrivesWhileThePlanIsStillPreparedIsRecordedWithOneWritePerStep() {
    advance();
    project(new EngineState.Paused());
    advance();
    assertEquals(MigrationStage.PREPARED, stage());

    answerSwap(true);

    assertEquals(MigrationStage.SWAPPED, stage());
  }

  @Test
  void aSecondPlanCannotTakeOrReleaseTheMigrationOfAnotherPlan() {
    runThroughSwapRequested();
    savePlan(OTHER_PLAN);
    requestRecord(records, OTHER_PLAN, Optional.empty());

    MigrationConductor.Step other = new MigrationConductor.Step(WORKSPACE,
        OTHER_PLAN, OLD, "corr-2");
    conductor.advance(other).await().indefinitely();

    MigrationRecord otherRecord = records.find(WORKSPACE, OTHER_PLAN, OLD)
        .await().indefinitely().orElseThrow();
    assertEquals(MigrationStage.ABORTED, otherRecord.stage());
    assertEquals(Optional.of("another_migration_open"), otherRecord.reason());
    assertEquals(Optional.of(PLAN.value()),
        runs.get(WORKSPACE, OLD).migrationOwner());
    assertEquals(MigrationStage.SWAP_REQUESTED, stage());
  }

  @Test
  void aNewRunThatClosedAtCreationIsNotStarted() {
    runThroughSwapAndSwapped();
    advance();
    targetVersion = Optional.of(new PublishedVersion(TO, "Compra", false));

    advance();
    advance();

    assertEquals(MigrationStage.DONE, stage());
    assertTrue(runs.get(WORKSPACE, NEW).isClosed());
    assertEquals(0, starts());
  }

  @Test
  void anOldRunClosedByAnotherCauseStillLetsTheNewRunStart() {
    runThroughSwapAndSwapped();
    project(new EngineState.Closed(Closing.Cause.FAILED, Optional.empty(),
        Optional.of("motor")));

    chain();

    assertEquals(MigrationStage.DONE, stage());
    assertEquals(1, starts());
    assertFalse(runs.get(WORKSPACE, NEW).isClosed());
  }

  @Test
  void aPauseRequestLostBetweenTheWritesIsRequestedAgain() {
    advance();
    assertFalse(runs.get(WORKSPACE, OLD).awaits(Kind.PAUSE));

    advance();

    assertTrue(runs.get(WORKSPACE, OLD).awaits(Kind.PAUSE));
    assertEquals(MigrationStage.PAUSING, stage());
  }

  @Test
  void aMigrationRequestSavedBeforeTheCrashIsNotTakenAsAnotherRunChange() {
    advance();
    project(new EngineState.Paused());
    runs.save(WORKSPACE, runs.get(WORKSPACE, OLD).requestMigration(
        bySystem("evt-own"), PLAN.value()), context("evt-own-migrate"))
        .await().indefinitely();

    advance();

    assertEquals(MigrationStage.PREPARED, stage());
  }

  @Test
  void aRunChangedAfterTheRequestAbortsBeforeTheSwap() {
    advance();
    project(new EngineState.Paused());
    advance();
    assertEquals(MigrationStage.PREPARED, stage());
    runs.touch(WORKSPACE, OLD);

    advance();

    assertEquals(MigrationStage.ABORTED, stage());
    assertEquals(Optional.of("run_changed_before_swap"),
        storedRecord().reason());
    assertEquals(0, countFacts("card.run-swap-requested.v1"));
  }

  @Test
  void aRunChangedSinceTheAnalysisAbortsBeforeThePause() {
    FlakyRecords fresh = new FlakyRecords();
    requestRecord(fresh, PLAN, Optional.of(new Revision(99)));
    conductorOn(fresh).advance(step()).await().indefinitely();

    MigrationRecord abortedRecord = fresh.find(WORKSPACE, PLAN, OLD)
        .await().indefinitely().orElseThrow();
    assertEquals(MigrationStage.ABORTED, abortedRecord.stage());
    assertEquals(Optional.of("migration_analysis_stale"),
        abortedRecord.reason());
    assertFalse(runs.get(WORKSPACE, OLD).awaits(Kind.PAUSE));
  }

  @Test
  void boardRefusalBeforeTheSwapAbortsAndResumesTheRunPausedByTheMigration() {
    runThroughSwapRequested();
    answerSwap(false, "milestones_unmapped");

    assertEquals(MigrationStage.ABORTED, stage());
    assertEquals(Optional.of("board_refused:milestones_unmapped"),
        storedRecord().reason());
    ProcessRun run = runs.get(WORKSPACE, OLD);
    assertFalse(run.awaits(Kind.MIGRATE));
    assertTrue(run.awaits(Kind.RESUME));
  }

  @Test
  void pauseThatNeverHappensTimesOutAndAbortsWithoutResuming() {
    advance();
    advance();
    clock.advance(PAUSE_TIMEOUT.plusSeconds(1));
    advance();

    assertEquals(MigrationStage.ABORTED, stage());
    assertEquals(Optional.of("pause_timeout"), storedRecord().reason());
    assertFalse(runs.get(WORKSPACE, OLD).awaits(Kind.RESUME));
  }

  @Test
  void analysisThatNoLongerMigratesAbortsAndResumesTheRun() {
    advance();
    project(new EngineState.Paused());
    verdict = new RunMigrationVerdict.NotMigratable(List.of());
    advance();

    assertEquals(MigrationStage.ABORTED, stage());
    assertEquals(Optional.of("not_migratable"), storedRecord().reason());
    assertTrue(runs.get(WORKSPACE, OLD).awaits(Kind.RESUME));
  }

  @Test
  void engineFailureAfterTheSwapRetriesTheStartWithoutFailingTheNewRun() {
    runThroughSwapAndSwapped();
    advance();
    advance();
    engine.failStarts = 1;

    assertThrows(RuntimeException.class, this::advance);
    assertEquals(MigrationStage.STARTED, stage());

    advance();
    assertEquals(MigrationStage.DONE, stage());
    assertFalse(runs.get(WORKSPACE, NEW).isClosed());
    assertEquals(1, runs.all(WORKSPACE).stream()
        .filter(run -> run.id().equals(NEW)).count());
  }

  @Test
  void aFailedRecordWriteAfterTheSwapDoesNotCloseTheOldRunTwice() {
    runThroughSwapAndSwapped();
    records.failNextSave = true;

    assertThrows(RuntimeException.class, this::advance);
    advance();

    assertEquals(MigrationStage.OLD_CLOSED, stage());
    assertEquals(1, countFacts("run.migrated.v1"));
  }

  @Test
  void targetVersionThatIsNotActiveAbortsBeforeTheSwap() {
    targetVersion = Optional.of(new PublishedVersion(TO, "Compra", false));
    advance();
    project(new EngineState.Paused());
    advance();
    advance();

    assertEquals(MigrationStage.ABORTED, stage());
    assertEquals(Optional.of("target_not_active"), storedRecord().reason());
    assertEquals(0, countFacts("card.run-swap-requested.v1"));
  }

  @Test
  void aSwapAnswerAfterTheAbortIsIgnored() {
    advance();
    advance();
    clock.advance(PAUSE_TIMEOUT.plusSeconds(1));
    advance();
    answerSwap(true);

    assertEquals(MigrationStage.ABORTED, stage());
  }

  @Test
  void aSwapWithoutAnAnswerIsSentAgainAfterTheQuietPeriodWithoutAborting() {
    runThroughSwapRequested();

    clock.advance(SWAP_RESEND_AFTER.plusSeconds(1));
    advance();

    assertEquals(MigrationStage.SWAP_REQUESTED, stage());
    assertEquals(2, countFacts("card.run-swap-requested.v1"));
    assertEquals(clock.instant(), storedRecord().updatedAt());
  }

  @Test
  void aPauseThatArrivesAfterTheTimeoutIsResumedByTheReconciliation() {
    advance();
    advance();
    clock.advance(PAUSE_TIMEOUT.plusSeconds(1));
    advance();
    project(new EngineState.Paused());
    advance();

    assertEquals(MigrationStage.ABORTED, stage());
    assertTrue(runs.get(WORKSPACE, OLD).awaits(Kind.RESUME));
    assertFalse(storedRecord().pausedByMigration());
  }

  @Test
  void reconciliationAdvancesQuietRecordsAndCountsTheRest() {
    ReconcileMigrations reconcile = new ReconcileMigrations(records, conductor,
        advancerOn(records), clock, Duration.ofSeconds(30));
    clock.advance(Duration.ofMinutes(1));

    ReconcileMigrations.Report report = reconcile.execute()
        .await().indefinitely();

    assertEquals(1, report.checked());
    assertEquals(1, report.advanced());
    assertEquals(0, report.failed());
    assertEquals(MigrationStage.PAUSING, stage());
  }

  private MigrationConductor conductorOn(MigrationRecords store) {
    MigrationTargets targets = (ws, plan, correlation) -> Uni.createFrom().item(
        new MigrationTarget(TO, targetVersion, List.of("ativo")));
    MigrationReanalysis reanalysis = (ws, plan, run, phase,
        correlation) -> Uni.createFrom().item(verdict);
    return new MigrationConductor(runs,
        new MigrationConductor.Tracking(store, advancerOn(store)),
        new MigrationConductor.PlanLookups(plans, targets, reanalysis), engine,
        clock,
        new MigrationConductor.Timings(PAUSE_TIMEOUT, SWAP_RESEND_AFTER),
        new DeletedWorkspaces(closures, status));
  }

  private AdvanceMigrationBatch advancerOn(MigrationRecords store) {
    InMemoryMigrationBatches batches = new InMemoryMigrationBatches();
    InMemoryMigrationAnalyses analyses = new InMemoryMigrationAnalyses();
    return new AdvanceMigrationBatch(batches, store, analyses,
        new InMemoryMigrationRequests(analyses, batches,
            new InMemoryMigrationRecords()),
        clock);
  }

  private void savePlan(MigrationPlanId id) {
    plans.save(WORKSPACE, new MigrationPlan(id, WORKSPACE, RunSamples.PROCESS,
        TO, Map.of(), Revision.unsaved(), Actor.system(), RunSamples.NOW))
        .await().indefinitely();
  }

  private static void requestRecord(MigrationRecords store,
      MigrationPlanId plan,
      Optional<Revision> analysed) {
    store.save(WORKSPACE, MigrationRecord.request(plan, Optional.empty(), OLD,
        NEW, false, Actor.of(RunSamples.BRUNO), RunSamples.NOW, analysed))
        .await().indefinitely();
  }

  private void runThroughSwapRequested() {
    advance();
    project(new EngineState.Paused());
    advance();
    advance();
    advance();
    assertEquals(MigrationStage.SWAP_REQUESTED, stage());
  }

  private void runThroughSwapAndSwapped() {
    runThroughSwapRequested();
    answerSwap(true);
  }

  private void advance() {
    conductor.advance(step()).await().indefinitely();
  }

  private void chain() {
    conductor.advanceUntilWait(step(), 16).await().indefinitely();
  }

  private MigrationConductor.Step step() {
    return new MigrationConductor.Step(WORKSPACE, PLAN, OLD, "corr-1");
  }

  private void answerSwap(boolean swapped) {
    answerSwap(swapped, "");
  }

  private void answerSwap(boolean swapped, String reason) {
    conductor.answerSwap(new MigrationConductor.SwapAnswer(WORKSPACE, PLAN, OLD,
        swapped, reason.isEmpty() ? Optional.empty() : Optional.of(reason),
        "corr-1")).await().indefinitely();
  }

  private void project(EngineState state) {
    ProcessRun current = runs.get(WORKSPACE, OLD);
    Change<ProcessRun> change = current.reconcile(state,
        bySystem("evt-projection"));
    runs.save(WORKSPACE, change, context("evt-projection")).await()
        .indefinitely();
  }

  private Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        clock.instant());
  }

  private CommandContext context(String key) {
    contexts++;
    return new CommandContext(Actor.system(),
        new IdempotencyKey(key + "#" + contexts),
        key + "#" + contexts, "corr-1");
  }

  private MigrationRecord storedRecord() {
    return records.find(WORKSPACE, PLAN, OLD).await().indefinitely()
        .orElseThrow();
  }

  private MigrationStage stage() {
    return storedRecord().stage();
  }

  private long countFacts(String type) {
    return runs.facts().stream().filter(fact -> fact.type().equals(type))
        .count();
  }

  private long starts() {
    return engine.calls().stream().filter(call -> call.startsWith("start "))
        .count();
  }

  private static RunMigrationVerdict migratable() {
    return new RunMigrationVerdict.Migratable(
        new ResumeEntry("step-in", "act-1",
            1, List.of(), Map.of(), Map.of(), null, null, null),
        List.of(), List.of());
  }

  /**
   * Um relógio que avança sob comando, para testar o prazo da pausa e do reenvio.
   */
  static final class MovingClock extends Clock {

    private Instant now;

    MovingClock(Instant start) {
      this.now = start;
    }

    void advance(Duration by) {
      now = now.plus(by);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  /**
   * O motor que pode recusar o início algumas vezes, como um motor fora do ar.
   */
  static final class FlakyEngine extends FakeExecutionEngine {

    int failStarts;

    @Override
    public Uni<Void> start(
        dev.processplatform.run.core.domain.model.ProcessRun run,
        CommandContext cause,
        Optional<ResumeEntry> resume) {
      if (failStarts > 0) {
        failStarts--;
        return Uni.createFrom()
            .failure(new IllegalStateException("motor fora"));
      }
      return super.start(run, cause, resume);
    }
  }

  /**
   * Os registros que recusam uma gravação, uma vez, como uma escrita condicional
   * perdida.
   */
  static final class FlakyRecords extends InMemoryMigrationRecords {

    boolean failNextSave;

    @Override
    public Uni<MigrationRecord> save(WorkspaceId workspace,
        MigrationRecord migrationRecord) {
      if (failNextSave) {
        failNextSave = false;
        return Uni.createFrom()
            .failure(new IllegalStateException("escrita perdida"));
      }
      return super.save(workspace, migrationRecord);
    }
  }

  private void assertNoNewRunAfterTheSwap() {
    try {
      advance();
      advance();
    } catch (RunError refusal) {
      assertEquals(RunError.Code.WORKSPACE_DELETED, refusal.code());
    }

    assertNull(runs.get(WORKSPACE, NEW));
  }

  @Test
  void createsNoRunForTheMigrationOfAMarkedWorkspace() {
    runThroughSwapAndSwapped();
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", RunSamples.NOW)).await().indefinitely();

    assertNoNewRunAfterTheSwap();
  }

  @Test
  void createsNoRunForTheMigrationOfAWorkspaceTheAccessSaysIsDeleted() {
    runThroughSwapAndSwapped();
    status.deleted();

    assertNoNewRunAfterTheSwap();
  }

  @Test
  void failsTheMigrationOfADeletedWorkspaceAfterTheSwapAndNeverResumesIt() {
    runThroughSwapAndSwapped();
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", RunSamples.NOW)).await().indefinitely();

    advance();
    advance();

    assertEquals(MigrationStage.FAILED, stage());
    assertEquals(Optional.of("workspace_deleted"), storedRecord().reason());

    ReconcileMigrations reconcile = new ReconcileMigrations(records, conductor,
        advancerOn(records), clock, Duration.ofSeconds(30));
    clock.advance(Duration.ofMinutes(1));
    ReconcileMigrations.Report report = reconcile.execute().await()
        .indefinitely();

    assertEquals(0, report.checked());
    assertNull(runs.get(WORKSPACE, NEW));
  }

  @Test
  void saysTheMigrationThatStoppedByTheDeletionWasAlreadyAbandoned() {
    runThroughSwapAndSwapped();
    status.deleted();
    advance();
    advance();
    assertEquals(MigrationStage.FAILED, stage());

    assertTrue(abandonedByDeletion(step()));
  }

  @Test
  void doesNotSayAbandonedForAMigrationThatStoppedForAnotherReason() {
    runThroughSwapRequested();
    answerSwap(false, "milestones_unmapped");
    assertEquals(MigrationStage.ABORTED, stage());

    assertFalse(abandonedByDeletion(step()));
  }

  @Test
  void doesNotSayAbandonedForAMigrationThatIsStillGoing() {
    advance();
    assertEquals(MigrationStage.PAUSING, stage());

    assertFalse(abandonedByDeletion(step()));
  }

  @Test
  void doesNotSayAbandonedForAMigrationWithoutARecord() {
    MigrationConductor.Step unknown = new MigrationConductor.Step(WORKSPACE,
        OTHER_PLAN, OLD, "corr-1");

    assertFalse(abandonedByDeletion(unknown));
  }

  private boolean abandonedByDeletion(MigrationConductor.Step step) {
    return conductor.abandonedByDeletion(step).await().indefinitely();
  }
}
