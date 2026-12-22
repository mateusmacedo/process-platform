package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.ANA;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.RunFact.MigrationAborted;
import dev.processplatform.run.core.domain.model.RunFact.MigrationRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunMigrated;
import dev.processplatform.run.core.domain.model.RunFact.RunStarted;

class ProcessRunMigrationTest {

  private static final ActivationId ACTIVATION = new ActivationId("act-1");
  private static final RunId NEW_RUN = new RunId("run-new");

  private static ProcessRun paused() {
    return activeRun().requestPause(Optional.of("Conferir"), byAna("k-pause"))
        .state().reconcile(new Paused(), bySystem("evt-paused")).state();
  }

  private static ProcessRun migrating() {
    return paused().requestMigration(byAna("k-migrate")).state();
  }

  private static ProcessRun migrated() {
    return migrating().closeMigrated(NEW_RUN, 2, ACTIVATION, Actor.of(ANA),
        "mig-1", bySystem("evt-migrated")).state();
  }

  @Test
  void migrationNeedsAPausedRunWithNothingPending() {
    assertRefused(Code.RUN_NOT_PAUSED,
        () -> activeRun().requestMigration(byAna("k-migrate")));
  }

  @Test
  void requestingMigrationKeepsThePausedRunAndRecordsThePendingRequest() {
    Change<ProcessRun> request = paused().requestMigration(byAna("k-migrate"));

    assertEquals(Lifecycle.PAUSED, request.state().lifecycle());
    assertTrue(request.state().awaits(Kind.MIGRATE));
    assertEquals(List.of(new MigrationRequested(
        request.facts().get(0).occurrence())), request.facts());
  }

  @Test
  void requestingMigrationTwiceChangesNothing() {
    assertTrue(migrating().requestMigration(byAna("k-again")).isEmpty());
  }

  @Test
  void aResumeAlreadyPendingRefusesTheMigration() {
    ProcessRun resuming = paused()
        .requestResumption(Optional.empty(), byAna("k-resume")).state();

    assertRefused(Code.CONFLICT,
        () -> resuming.requestMigration(byAna("k-migrate")));
  }

  @Test
  void aPendingMigrationRefusesEveryOtherRequest() {
    ProcessRun migrating = migrating();

    assertRefused(Code.MIGRATION_IN_PROGRESS,
        () -> migrating.requestCancellation(Optional.empty(),
            byAna("k-cancel")));
    assertRefused(Code.MIGRATION_IN_PROGRESS,
        () -> migrating.requestResumption(Optional.empty(),
            byAna("k-resume")));
    assertRefused(Code.MIGRATION_IN_PROGRESS,
        () -> migrating.requestPause(Optional.empty(), byAna("k-pause")));
    assertRefused(Code.MIGRATION_IN_PROGRESS,
        () -> migrating.requestSignal(ACTIVATION, "evento", byAna("k-sig")));
    assertRefused(Code.MIGRATION_IN_PROGRESS,
        () -> migrating.requestResolution(new IncidentId("inc-1"),
            null, byAna("k-res")));
  }

  @Test
  void abortingTheMigrationClearsThePendingRequestAndKeepsThePause() {
    Change<ProcessRun> abort = migrating().abortMigration(byAna("k-abort"));

    assertEquals(Lifecycle.PAUSED, abort.state().lifecycle());
    assertTrue(abort.state().pending().isEmpty());
    assertInstanceOf(MigrationAborted.class, abort.facts().get(0));
  }

  @Test
  void abortingWithoutAMigrationChangesNothing() {
    assertTrue(paused().abortMigration(byAna("k-abort")).isEmpty());
  }

  @Test
  void closingAsMigratedEmitsOnlyTheMigratedFact() {
    Change<ProcessRun> close = migrating().closeMigrated(NEW_RUN, 2, ACTIVATION,
        Actor.of(ANA), "mig-1", bySystem("evt-migrated"));

    ProcessRun run = close.state();
    assertTrue(run.isClosed());
    assertEquals(Closing.Cause.MIGRATED, run.closing().orElseThrow().cause());
    assertEquals(Optional.of(NEW_RUN), run.migratedTo());
    assertTrue(run.pending().isEmpty());
    assertEquals(1, close.facts().size());
    RunMigrated fact = assertInstanceOf(RunMigrated.class,
        close.facts().get(0));
    assertEquals("run.migrated.v1", fact.type());
    assertEquals("run-new", fact.migratedTo());
    assertEquals(2, fact.toVersion());
    assertEquals("mig-1", fact.migrationId());
  }

  @Test
  void closingAsMigratedTwiceToTheSameRunChangesNothing() {
    assertTrue(migrated().closeMigrated(NEW_RUN, 2, ACTIVATION, Actor.of(ANA),
        "mig-1", bySystem("evt-again")).isEmpty());
  }

  @Test
  void closingAsMigratedToAnotherRunIsRefused() {
    ProcessRun migrated = migrated();

    assertRefused(Code.RUN_CLOSED, () -> migrated.closeMigrated(
        new RunId("run-other"), 2, ACTIVATION, Actor.of(ANA), "mig-2",
        bySystem("evt-other")));
  }

  @Test
  void aRunClosedByAnotherCauseCannotBeMigrated() {
    ProcessRun failed = activeRun().reconcile(
        new EngineState.Closed(Closing.Cause.FAILED, Optional.empty(),
            Optional.of("Atividade quebrou")),
        bySystem("evt-fail")).state();

    assertRefused(Code.RUN_CLOSED, () -> failed.closeMigrated(NEW_RUN, 2,
        ACTIVATION, Actor.of(ANA), "mig-1", bySystem("evt-migrated")));
  }

  @Test
  void theNewRunInheritsTheChainAndTheTriggerAndPointsBack() {
    ProcessRun old = migrated();

    Change<ProcessRun> start = ProcessRun.startMigrated(NEW_RUN, old,
        new ProcessRef(old.process().processId(), 2),
        Optional.of(new PublishedVersion(new ProcessRef(
            old.process().processId(), 2), "Processo", true)),
        List.of(), byAna("k-start"));

    ProcessRun run = start.state();
    assertEquals(Lifecycle.ACTIVE, run.lifecycle());
    assertEquals(Optional.of(old.id()), run.migratedFrom());
    assertEquals(old.chain(), run.chain());
    assertEquals(old.trigger(), run.trigger());
    assertEquals(old.cardAssignee(), run.cardAssignee());
    assertEquals(2, run.process().version());
    RunStarted started = assertInstanceOf(RunStarted.class,
        start.facts().get(0));
    assertEquals(Optional.of(old.id().value()), started.migratedFrom());
  }

  @Test
  void theNewRunIsRefusedWhenTheOldRunWasNotMigratedToIt() {
    RunId otherRun = new RunId("run-other");
    ProcessRun previous = migrated();
    ProcessRef target = new ProcessRef("processo", 2);
    Optional<PublishedVersion> noVersion = Optional.empty();
    List<String> noMilestones = List.of();
    Authorship by = byAna("k-start");

    assertThrows(IllegalArgumentException.class,
        () -> ProcessRun.startMigrated(otherRun, previous, target, noVersion,
            noMilestones, by));
  }

  @Test
  void aRunThatWasNeverMigratedHasNoLinkToAnotherRun() {
    ProcessRun run = activeRun();

    assertEquals(Optional.empty(), run.migratedFrom());
    assertEquals(Optional.empty(), run.migratedTo());
  }
}
