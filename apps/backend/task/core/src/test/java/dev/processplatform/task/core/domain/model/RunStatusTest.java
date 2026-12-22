package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.RUN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class RunStatusTest {

  private static final Revision STORED = new Revision(3);
  private static final RunStatus PAUSED_AT_9 = new RunStatus(RUN,
      new RunPause(true, 9), false, 0, STORED);
  private static final RunStatus ENDED_AT_12 = new RunStatus(RUN,
      new RunPause(true, 9), true, 12, STORED);

  @Test
  void startsWithNoControlOfTheRun() {
    RunStatus unknown = RunStatus.unknown(RUN);

    assertEquals(RunPause.unknown(), unknown.pause());
    assertEquals(false, unknown.closed());
    assertEquals(0, unknown.closedVersion());
    assertEquals(Revision.unsaved(), unknown.revision());
  }

  @Test
  void thePauseAndTheResumptionAdvanceOnlyWithANewerRevision() {
    RunStatus paused = RunStatus.unknown(RUN).paused(9).orElseThrow();
    RunStatus resumed = paused.resumed(10).orElseThrow();

    assertEquals(new RunPause(true, 9), paused.pause());
    assertEquals(new RunPause(false, 10), resumed.pause());
    assertEquals(Revision.unsaved(), resumed.revision());
  }

  @Test
  void aRepeatedOrLatePauseOrResumptionLeavesTheRecordAsItIs() {
    assertEquals(Optional.empty(), PAUSED_AT_9.paused(9));
    assertEquals(Optional.empty(), PAUSED_AT_9.resumed(8));
    assertEquals(Optional.empty(), PAUSED_AT_9.resumed(9));
  }

  @Test
  void theEndKeepsTheLastPauseAndCannotBeUndone() {
    RunStatus ended = PAUSED_AT_9.ended(12).orElseThrow();

    assertEquals(ENDED_AT_12, ended);
    assertEquals(Optional.empty(), ended.ended(12));
    assertEquals(Optional.empty(), ended.ended(15));
    assertEquals(Optional.empty(), ended.resumed(13));
    assertEquals(Optional.empty(), ended.paused(14));
  }

  @Test
  void refusesARevisionOfTheEndThatDoesNotFit() {
    RunPause none = RunPause.unknown();
    Revision first = new Revision(1);

    assertThrows(IllegalArgumentException.class,
        () -> new RunStatus(RUN, none, true, -1, first));
    assertThrows(IllegalArgumentException.class,
        () -> new RunStatus(RUN, none, false, 4, first));
  }
}
