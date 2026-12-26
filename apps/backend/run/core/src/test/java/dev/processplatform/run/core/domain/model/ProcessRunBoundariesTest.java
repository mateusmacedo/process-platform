package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityCancelled;
import dev.processplatform.run.core.domain.model.InterpreterEffect.BoundariesArmed;
import dev.processplatform.run.core.domain.model.InterpreterEffect.BoundaryTriggered;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;

/** Os eventos de borda no agregado e na linha do tempo da execução. */
class ProcessRunBoundariesTest {

  private static final String EVENT = "evt-step";
  private static final BoundaryRef DEADLINE = new BoundaryRef("prazo",
      "Prazo esgotado", "timer");
  private static final BoundaryRef NOTICE = new BoundaryRef("aviso", "Aviso",
      "message");
  private static final ArmedBoundary BY_TIME = new ArmedBoundary("aprovar",
      Optional.of(TOKEN_1), DEADLINE, true, Optional.of(NOW));
  private static final ArmedBoundary OF_THE_BLOCK = new ArmedBoundary("sub",
      Optional.empty(), NOTICE, false, Optional.empty());

  private static ProcessRun armedRun() {
    return activeRun().project(
        new BoundariesArmed(List.of(BY_TIME, OF_THE_BLOCK)), bySystem(EVENT))
        .state();
  }

  private static ProcessRun finished(ProcessRun run) {
    return run.project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-end")).state();
  }

  /** A borda que espera a segunda ocorrência do ciclo dado. */
  private static ArmedBoundary repeating(String cycle, boolean interrupting) {
    return new ArmedBoundary("aprovar", Optional.of(TOKEN_1), DEADLINE,
        interrupting, Optional.of(NOW), Optional.of(
            new BoundaryCycle(cycle, 2, NOW.minus(Duration.ofHours(2)))));
  }

  private static BoundaryFiring firedAfter(Duration sinceArmed) {
    return new BoundaryFiring(NOW, NOW.minusSeconds(60),
        NOW.minusSeconds(60).plus(sinceArmed));
  }

  @Test
  void theArmedBoundariesChangeWithoutAFact() {
    Change<ProcessRun> armed = activeRun()
        .project(new BoundariesArmed(List.of(BY_TIME)), bySystem(EVENT));

    assertEquals(List.of(), armed.facts());
    assertEquals(List.of(BY_TIME), armed.state().boundaries());
    assertEquals(List.of(), armed.state()
        .project(new BoundariesArmed(List.of()), bySystem("evt-2")).state()
        .boundaries());
  }

  @Test
  void theArmedBoundariesSurviveAnIntervention() {
    ProcessRun pausing = armedRun()
        .requestPause(Optional.empty(), byAna("k-pause")).state();

    assertEquals(List.of(BY_TIME, OF_THE_BLOCK), pausing.boundaries());
  }

  @Test
  void theClosedRunHasNoArmedBoundaryAndRecordsNoOther() {
    ProcessRun closed = finished(armedRun());

    assertEquals(List.of(), closed.boundaries());
    assertTrue(closed.project(new BoundariesArmed(List.of(BY_TIME)),
        bySystem("evt-late")).isEmpty());
  }

  @Test
  void eachActivationHasOnlyItsOwnBoundaries() {
    List<ArmedBoundary> armed = List.of(BY_TIME, OF_THE_BLOCK);

    assertEquals(List.of(BY_TIME), ArmedBoundary.of(TOKEN_1, armed));
    assertEquals(List.of(), ArmedBoundary.of(TOKEN_2, armed));
  }

  @Test
  void theBoundaryThatFiredByTimeBecomesAFact() {
    BoundaryFiring firing = firedAfter(Duration.ofSeconds(61));
    Change<ProcessRun> fired = activeRun().project(
        new BoundaryTriggered("aprovar", "Aprovar", DEADLINE, true, firing, 2),
        bySystem(EVENT));

    assertEquals(List.of(new RunFact.BoundaryTriggered(
        occurrence("system", EVENT), "aprovar", "Aprovar", DEADLINE, true,
        firing, 2)), fired.facts());
    assertEquals("run.boundary-triggered.v1", fired.facts().get(0).type());
  }

  @Test
  void theActivityABoundaryCancelledSaysWhichOne() {
    Change<ProcessRun> cancelled = activeRun().project(
        new ActivityCancelled(TOKEN_1, "cobrar", "Cobrar", "Requisição HTTP",
            Optional.empty(), Optional.of(DEADLINE)),
        bySystem(EVENT));

    assertEquals(List.of(new RunFact.ActivityCancelled(
        occurrence("system", EVENT), "token-1", "cobrar", "Cobrar",
        "Requisição HTTP", Optional.empty(), Optional.of(DEADLINE))),
        cancelled.facts());
  }

  @Test
  void theDelayCountsFromTheInstantTheClockMarked() {
    assertEquals(Duration.ofSeconds(1),
        firedAfter(Duration.ofSeconds(61)).delay());
  }

  @Test
  void theDateAlreadyPastWhenTheClockArmedIsNoDelay() {
    BoundaryFiring past = new BoundaryFiring(NOW.minusSeconds(86_400), NOW,
        NOW);

    assertEquals(Duration.ZERO, past.delay());
  }

  @Test
  void theOccurrenceLeftBehindIsADelayBecauseItsInstantCameFromTheCycle() {
    BoundaryFiring late = new BoundaryFiring(NOW.minusSeconds(3_600), NOW, NOW,
        Optional.of(3));

    assertEquals(Duration.ofHours(1), late.delay());
  }

  @Test
  void theFactKeepsTheNumberOfTheOccurrence() {
    BoundaryFiring second = new BoundaryFiring(NOW, NOW.minusSeconds(60), NOW,
        Optional.of(2));
    Change<ProcessRun> fired = activeRun().project(new BoundaryTriggered(
        "aprovar", "Aprovar", DEADLINE, false, second, 0), bySystem(EVENT));

    assertEquals(List.of(new RunFact.BoundaryTriggered(
        occurrence("system", EVENT), "aprovar", "Aprovar", DEADLINE, false,
        second, 0)), fired.facts());
  }

  @Test
  void theArmedBoundarySaysHowManyTimesItFires() {
    assertEquals(Optional.of(3), repeating("R3/PT1H", false).occurrences());
    assertEquals(Optional.empty(), repeating("R/PT1H", false).occurrences());
    assertEquals(Optional.of(1), repeating("R/PT1H", true).occurrences());
    assertEquals(Optional.empty(), BY_TIME.occurrences());
  }
}
