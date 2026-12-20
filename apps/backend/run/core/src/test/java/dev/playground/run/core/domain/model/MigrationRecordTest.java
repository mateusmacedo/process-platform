package dev.playground.run.core.domain.model;

import static dev.playground.run.core.RunSamples.BRUNO;
import static dev.playground.run.core.RunSamples.NOW;
import static dev.playground.run.core.RunSamples.RUN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.process.graph.domain.model.ResumeEntry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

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
    MigrationRecord record = requested();
    while (record.stage() != stage) {
      record = record.advance(record.stage().next(), NOW);
    }
    return record;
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
    MigrationRecord record = at(MigrationStage.SWAPPED);
    assertEquals(record, record.advance(MigrationStage.SWAPPED, NOW));
  }

  @Test
  void refusesToSkipOrGoBack() {
    MigrationRecord record = requested();
    assertThrows(MigrationError.class,
        () -> record.advance(MigrationStage.PREPARED, NOW));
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
    assertThrows(MigrationError.class, () -> MigrationRecord.request(PLAN,
        Optional.empty(), RUN, RUN, false, Actor.of(BRUNO), NOW));
  }

  @Test
  void endRejectsAnyStageOtherThanAbortedOrFailed() {
    assertThrows(MigrationError.class,
        () -> requested().end(MigrationStage.DONE, "x", NOW));
  }
}
