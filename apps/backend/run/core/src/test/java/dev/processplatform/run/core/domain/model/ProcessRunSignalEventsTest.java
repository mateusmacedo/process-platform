package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalSubscriptions;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalThrown;

/** Os sinais do processo na escuta e na linha do tempo da execução. */
class ProcessRunSignalEventsTest {

  private static final SignalSubscription NAMED = new SignalSubscription(
      "esperar", "token-1", "parada");
  private static final SignalSubscription ANY = new SignalSubscription(
      "borda", "token-2", null);

  private static ProcessRun listening(SignalSubscription... subscriptions) {
    return activeRun()
        .project(new SignalSubscriptions(List.of(subscriptions)),
            bySystem("evt-1"))
        .state();
  }

  @Test
  void theSubscriptionsChangeWhatTheRunListensToWithoutFacts() {
    Change<ProcessRun> change = activeRun().project(
        new SignalSubscriptions(List.of(NAMED, ANY, NAMED)),
        bySystem("evt-1"));

    assertEquals(List.of(), change.facts());
    assertEquals(List.of(NAMED, ANY), change.state().listening().current());
    assertEquals(List.of(NAMED, ANY), change.state().listening().added());
    assertTrue(change.state().listening().changed());
  }

  @Test
  void theListeningReadFromStorageOnlyChangesByDifference() {
    SignalListening read = SignalListening.of(List.of(NAMED));

    assertFalse(read.changed());
    assertEquals(List.of(NAMED), read.to(List.of(ANY)).released());
    assertEquals(List.of(ANY), read.to(List.of(ANY)).added());
  }

  @Test
  void theClosedRunStopsListeningAndIgnoresNewSubscriptions() {
    ProcessRun closed = listening(NAMED)
        .project(new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
            bySystem("evt-2"))
        .state();

    Change<ProcessRun> late = closed.project(
        new SignalSubscriptions(List.of(ANY)), bySystem("evt-3"));

    assertEquals(List.of(), closed.listening().current());
    assertEquals(List.of(), late.state().listening().current());
  }

  @Test
  void theThrownAndCaughtSignalsBecomeFacts() {
    ProcessRun run = activeRun();

    Change<ProcessRun> thrown = run.project(new SignalThrown("x", "Avisar",
        "parada", Map.of("motivo", "chuva")), bySystem("evt-1"));
    Change<ProcessRun> caught = run.project(new SignalCaught("sub", "Separar",
        "borda", "Parada", "parada", true), bySystem("evt-2"));

    assertEquals(List.of(new RunFact.SignalThrown(
        occurrence("system", "evt-1"), "x", "Avisar", "parada",
        Map.of("motivo", "chuva"))), thrown.facts());
    assertEquals(List.of(new RunFact.SignalCaught(
        occurrence("system", "evt-2"), "sub", "Separar", "borda", "Parada",
        "parada", true)), caught.facts());
    assertEquals("run.signal-thrown.v1", thrown.facts().get(0).type());
    assertEquals("run.signal-caught.v1", caught.facts().get(0).type());
  }

  @Test
  void theClosedRunDoesNotRecordSignals() {
    ProcessRun closed = activeRun().project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-1")).state();

    Change<ProcessRun> late = closed.project(
        new SignalThrown("x", "Avisar", "parada", Map.of()),
        bySystem("evt-2"));

    assertEquals(List.of(), late.facts());
  }
}
