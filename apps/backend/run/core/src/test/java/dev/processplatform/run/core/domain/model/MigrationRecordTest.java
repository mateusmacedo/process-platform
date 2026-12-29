package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.RUN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ResumeEntry;

class MigrationRecordTest {

  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final RunId NEW_RUN = new RunId("r-2");
  private static final ResumeEntry ENTRY = new ResumeEntry("t2", "token-1", 2,
      List.of(), Map.of(), Map.of(), null, null, null);

  private static MigrationRecord requested() {
    return MigrationRecord.request(PLAN, Optional.empty(), RUN, NEW_RUN, true,
        Actor.of(BRUNO), NOW);
  }

  private static MigrationRecord at(MigrationStage stage) {
    MigrationRecord migrationRecord = requested();
    while (migrationRecord.stage() != stage) {
      migrationRecord = migrationRecord.advance(migrationRecord.stage().next(),
          NOW);
    }
    return migrationRecord;
  }

  @Test
  void walksTheFlowToDone() {
    MigrationRecord prepared = at(MigrationStage.PAUSING).prepare(ENTRY, NOW);
    assertEquals(MigrationStage.PREPARED, prepared.stage());
    assertEquals(Optional.of(ENTRY), prepared.resume());
    assertTrue(at(MigrationStage.DONE).stage().terminal());
  }

  @Test
  void repeatingTheCurrentStageChangesNothing() {
    MigrationRecord swappedRecord = at(MigrationStage.SWAPPED);
    assertEquals(swappedRecord,
        swappedRecord.advance(MigrationStage.SWAPPED, NOW));
  }

  @Test
  void refusesToSkipOrGoBack() {
    MigrationRecord requestedRecord = requested();
    assertThrows(MigrationError.class,
        () -> requestedRecord.advance(MigrationStage.PREPARED, NOW));
    MigrationRecord swapped = at(MigrationStage.SWAPPED);
    assertThrows(MigrationError.class,
        () -> swapped.advance(MigrationStage.PREPARED, NOW));
  }

  @Test
  void abortsBeforeTheSwapButNotAfter() {
    MigrationRecord aborted = at(MigrationStage.PREPARED)
        .end(MigrationStage.ABORTED, "board recusou a troca", NOW);
    assertEquals(MigrationStage.ABORTED, aborted.stage());
    assertEquals(Optional.of("board recusou a troca"), aborted.reason());

    MigrationRecord swapped = at(MigrationStage.SWAPPED);
    assertThrows(MigrationError.class,
        () -> swapped.end(MigrationStage.FAILED, "falha", NOW));
    assertThrows(MigrationError.class,
        () -> swapped.end(MigrationStage.ABORTED, "recusa", NOW));
  }

  @Test
  void terminalRecordsDoNotAdvance() {
    MigrationRecord aborted = requested()
        .end(MigrationStage.ABORTED, "motivo", NOW);
    assertThrows(MigrationError.class,
        () -> aborted.advance(MigrationStage.PAUSING, NOW));
  }

  @Test
  void prepareIsIdempotentForTheSameEntryAndRefusesAnotherOne() {
    MigrationRecord prepared = at(MigrationStage.PAUSING).prepare(ENTRY, NOW);
    assertEquals(prepared, prepared.prepare(ENTRY, NOW));
    ResumeEntry other = new ResumeEntry("t3", "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null);
    assertThrows(MigrationError.class, () -> prepared.prepare(other, NOW));
  }

  @Test
  void theNewRunMustBeAnotherRun() {
    Actor author = Actor.of(BRUNO);
    assertThrows(MigrationError.class, () -> MigrationRecord.request(PLAN,
        Optional.empty(), RUN, RUN, false, author, NOW));
  }

  @Test
  void endRejectsAnyStageOtherThanAbortedOrFailed() {
    MigrationRecord requested = requested();
    assertThrows(MigrationError.class,
        () -> requested.end(MigrationStage.DONE, "x", NOW));
  }
}
