package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityCancelled;
import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ScopeTerminated;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;
import dev.processplatform.run.core.domain.model.TerminatedScope.Subprocess;

/** O Fim de término na linha do tempo e no encerramento da execução. */
class ProcessRunTerminationTest {

  private static final String EVENT = "evt-step";
  private static final Termination STOP = new Termination("parar",
      "Encerrar tudo");
  private static final Outcome REFUSED = new Outcome(Outcome.Kind.REJECTED,
      "Recusado");
  private static final TerminatedScope PROCESS = new TerminatedScope(
      Optional.empty(), 2, 3, 1, 1);
  private static final TerminatedScope BLOCK = new TerminatedScope(
      Optional.of(new Subprocess("cotar", "Cotar")), 1, 0, 0, 0);

  @Test
  void theTerminationOfALevelBecomesAFactAndTheRunGoesOn() {
    Change<ProcessRun> terminated = activeRun()
        .project(new ScopeTerminated(STOP, BLOCK), bySystem(EVENT));

    assertEquals(List.of(new RunFact.ScopeTerminated(
        occurrence("system", EVENT), STOP, BLOCK)), terminated.facts());
    assertEquals("run.scope-terminated.v1", terminated.facts().get(0).type());
    assertEquals(Lifecycle.ACTIVE, terminated.state().lifecycle());
  }

  @Test
  void theClosedRunRecordsNoOtherTermination() {
    ProcessRun closed = activeRun()
        .project(new Finished(REFUSED), bySystem("evt-end")).state();

    assertTrue(closed
        .project(new ScopeTerminated(STOP, PROCESS), bySystem("evt-late"))
        .isEmpty());
    assertTrue(closed.project(new Finished(REFUSED, Optional.of(STOP)),
        bySystem("evt-late")).isEmpty());
  }

  @Test
  void theRunThatATerminationClosedSaysWhichEndItWas() {
    Change<ProcessRun> finished = activeRun().project(
        new Finished(REFUSED, Optional.of(STOP)), bySystem(EVENT));

    assertEquals(
        Optional.of(new Closing(Closing.Cause.COMPLETED, Optional.of(REFUSED),
            Optional.empty(), NOW, Optional.of(STOP))),
        finished.state().closing());
    assertEquals(
        List.of(new RunFact.RunClosed(occurrence("system", EVENT), "c-1",
            "b-1", "completed", Optional.of(REFUSED), Optional.empty(),
            Optional.of(STOP))),
        finished.facts());
  }

  @Test
  void theRunWhosePathsEndedByThemselvesHasNoTermination() {
    Change<ProcessRun> finished = activeRun().project(new Finished(REFUSED),
        bySystem(EVENT));

    assertEquals(Optional.empty(),
        finished.state().closing().flatMap(Closing::termination));
    assertEquals(
        List.of(new RunFact.RunClosed(occurrence("system", EVENT), "c-1",
            "b-1", "completed", Optional.of(REFUSED), Optional.empty())),
        finished.facts());
  }

  @Test
  void theTaskOfATerminatedLevelLeavesWithItsOwnReason() {
    ProcessRun open = activeRun()
        .project(new StepOpened(TOKEN_1, "aprovar", "Aprovar", simpleForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-open"))
        .state();

    Change<ProcessRun> withdrawn = open.project(new StepWithdrawn(TOKEN_1,
        "aprovar", "Aprovar", StepWithdrawn.Reason.TERMINATED),
        bySystem(EVENT));

    assertEquals(
        List.of(new RunFact.TaskWithdrawn(occurrence("system", EVENT),
            "r-1.token-1", "token-1", "terminated")),
        withdrawn.facts());
  }

  @Test
  void theActivityTheTerminationCancelledSaysWhichEndItWas() {
    Change<ProcessRun> cancelled = activeRun().project(
        new ActivityCancelled(TOKEN_1, "cobrar", "Cobrar", "Requisição HTTP",
            Optional.empty(), Optional.empty(), Optional.of(STOP)),
        bySystem(EVENT));

    assertEquals(List.of(new RunFact.ActivityCancelled(
        occurrence("system", EVENT), "token-1", "cobrar", "Cobrar",
        "Requisição HTTP", Optional.empty(), Optional.empty(),
        Optional.of(STOP))), cancelled.facts());
  }

  @Test
  void theStepTheClockDecidedKeepsTheInstantsOfTheFiring() {
    TimerFiring firing = new TimerFiring(NOW, NOW.minusSeconds(60), NOW);
    Change<ProcessRun> decided = activeRun().project(
        new DecisionTaken(Optional.empty(), "esperar", "Esperar",
            List.of("Seguir"), Optional.of(firing)),
        bySystem(EVENT));

    assertEquals(List.of(new RunFact.StepDecided(occurrence("system", EVENT),
        Optional.empty(), "esperar", "Esperar", List.of("Seguir"),
        Optional.of(firing))), decided.facts());
  }

  @ParameterizedTest
  @CsvSource({"2026-12-10T11:59:00Z,60", "2026-12-10T12:01:00Z,0"})
  void theDelayOfTheClockIgnoresADateAlreadyPastWhenItArmed(String armedAt,
      long seconds) {
    TimerFiring firing = new TimerFiring(NOW,
        Instant.parse(armedAt), NOW.plusSeconds(60));

    assertEquals(Duration.ofSeconds(seconds), firing.delay());
  }

  @Test
  void theLevelIsTheWholeProcessOrOneSubprocess() {
    assertEquals("process", PROCESS.level());
    assertEquals("subprocess", BLOCK.level());
  }

  @Test
  void noCountOfTheTerminationIsNegative() {
    Optional<Subprocess> whole = Optional.empty();

    assertThrows(IllegalArgumentException.class,
        () -> new TerminatedScope(whole, -1, 0, 0, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new TerminatedScope(whole, 0, -1, 0, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new TerminatedScope(whole, 0, 0, -1, 0));
    assertThrows(IllegalArgumentException.class,
        () -> new TerminatedScope(whole, 0, 0, 0, -1));
  }

  @ParameterizedTest
  @EnumSource(value = Closing.Cause.class, names = "COMPLETED",
      mode = EnumSource.Mode.EXCLUDE)
  void onlyTheCompletedRunWasClosedByATermination(Closing.Cause cause) {
    Optional<Outcome> outcome = Optional.empty();
    Optional<String> reason = Optional.empty();
    Optional<Termination> termination = Optional.of(STOP);

    assertThrows(IllegalArgumentException.class,
        () -> new Closing(cause, outcome, reason, NOW, termination));
  }
}
