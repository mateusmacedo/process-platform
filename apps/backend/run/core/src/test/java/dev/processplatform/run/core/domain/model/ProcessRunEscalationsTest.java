package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationOrigin;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationPropagated;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationThrown;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationUnresolved;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;

/** As escalações do processo na linha do tempo da execução. */
class ProcessRunEscalationsTest {

  @Test
  void theFourEscalationFactsGoToTheTimelineWithoutChangingTheRun() {
    ProcessRun run = activeRun();

    Change<ProcessRun> thrown = run.project(new EscalationThrown("x", "Avisar",
        Optional.of("LATE"), "Atraso", EscalationOrigin.EVENT),
        bySystem("evt-1"));
    Change<ProcessRun> caught = run.project(new EscalationCaught("sub",
        "Separar", "atraso", "Atraso", Optional.empty(), false, true),
        bySystem("evt-2"));
    Change<ProcessRun> unresolved = run.project(new EscalationUnresolved("sp",
        "Pagar", Optional.of("LATE"), "Atraso", EscalationOrigin.CHILD),
        bySystem("evt-3"));
    Change<ProcessRun> propagated = run.project(
        new EscalationPropagated(Optional.of("LATE"), "Atraso"),
        bySystem("evt-4"));

    assertEquals(List.of(new RunFact.EscalationThrown(
        occurrence("system", "evt-1"), "x", "Avisar", Optional.of("LATE"),
        "Atraso", "event")), thrown.facts());
    assertEquals(List.of(new RunFact.EscalationCaught(
        occurrence("system", "evt-2"), "sub", "Separar", "atraso", "Atraso",
        Optional.empty(), false, true)), caught.facts());
    assertEquals(List.of(new RunFact.EscalationUnresolved(
        occurrence("system", "evt-3"), "sp", "Pagar", Optional.of("LATE"),
        "Atraso", "child")), unresolved.facts());
    assertEquals(List.of(new RunFact.EscalationPropagated(
        occurrence("system", "evt-4"), Optional.of("LATE"), "Atraso")),
        propagated.facts());
    assertEquals(run.activations(), thrown.state().activations());
    assertEquals(List.of("run.escalation-thrown.v1",
        "run.escalation-caught.v1", "run.escalation-unresolved.v1",
        "run.escalation-propagated.v1"),
        List.of(thrown.facts().get(0).type(), caught.facts().get(0).type(),
            unresolved.facts().get(0).type(),
            propagated.facts().get(0).type()));
  }

  @Test
  void theClosedRunDoesNotRecordEscalations() {
    ProcessRun closed = activeRun().project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-1")).state();

    Change<ProcessRun> late = closed.project(
        new EscalationPropagated(Optional.empty(), "Atraso"),
        bySystem("evt-2"));

    assertEquals(List.of(), late.facts());
  }
}
