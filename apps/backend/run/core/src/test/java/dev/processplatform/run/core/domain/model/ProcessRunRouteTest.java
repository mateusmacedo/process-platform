package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.EventRace.Branch;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EventRaceDecided;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.InputsReceived;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RunStartTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

/**
 * O Início usado, as entradas da chamada e a corrida de um gateway de eventos na
 * execução.
 */
class ProcessRunRouteTest {

  private static final String EVENT = "evt-step";
  private static final StartTaken BY_MESSAGE = new StartTaken("pedido",
      "Pedido recebido", Optional.of("message"), Optional.of("Pedido"));
  private static final StartTaken BY_HAND = new StartTaken("manual",
      "Aberto à mão", Optional.empty(), Optional.empty());
  private static final EventRace RACE = new EventRace(
      new Branch("espera", "Resposta ou prazo"),
      new Branch("resposta", "Resposta do fornecedor"),
      Optional.of("message"), List.of(new Branch("prazo", "Prazo")));
  private static final Finished END = new Finished(
      new Outcome(Outcome.Kind.COMPLETED, "Concluído"));

  @Test
  void theRunKeepsTheStartItTookAndTellsIt() {
    Change<ProcessRun> taken = activeRun()
        .project(new RunStartTaken(BY_MESSAGE), bySystem(EVENT));

    assertEquals(Optional.of(BY_MESSAGE), taken.state().start());
    assertEquals(List.of(new RunFact.RunStartTaken(
        occurrence("system", EVENT), BY_MESSAGE)), taken.facts());
    assertEquals("run.start-taken.v1", taken.facts().get(0).type());
  }

  @Test
  void theStartIsToldOnce() {
    ProcessRun taken = activeRun()
        .project(new RunStartTaken(BY_MESSAGE), bySystem(EVENT)).state();

    assertTrue(taken.project(new RunStartTaken(BY_HAND), bySystem("evt-late"))
        .isEmpty());
  }

  @Test
  void theRunNobodyChoseTheStartOfHasNone() {
    assertEquals(Optional.empty(), activeRun().start());
  }

  @Test
  void theStartSurvivesTheWaitsAndTheEndOfTheRun() {
    ProcessRun waiting = activeRun()
        .project(new RunStartTaken(BY_HAND), bySystem(EVENT)).state()
        .project(new SignalWaitStarted(TOKEN_1, "resposta", "Resposta",
            Optional.of("Pago"), Optional.empty()), bySystem("evt-wait"))
        .state();

    assertEquals(Optional.of(BY_HAND), waiting.start());
    assertEquals(Optional.of(BY_HAND),
        waiting.project(END, bySystem("evt-end")).state().start());
  }

  @Test
  void theRunThatTakesThePlaceOfAnotherKeepsHowTheWorkStarted() {
    ProcessRun previous = activeRun()
        .project(new RunStartTaken(BY_MESSAGE), bySystem(EVENT)).state()
        .project(END, bySystem("evt-end")).state();

    ProcessRun next = ProcessRun.startMigrated(new RunId("r-2"), previous,
        new ProcessRef("p-buy", 3), Optional.of(VERSION), List.of(),
        bySystem("evt-move")).state();

    assertEquals(Optional.of(BY_MESSAGE), next.start());
  }

  @Test
  void theDecidedRaceBecomesAFactAndTheRunGoesOn() {
    Change<ProcessRun> decided = activeRun()
        .project(new EventRaceDecided(RACE), bySystem(EVENT));

    assertEquals(List.of(new RunFact.EventRaceDecided(
        occurrence("system", EVENT), RACE)), decided.facts());
    assertEquals("run.event-race-decided.v1", decided.facts().get(0).type());
    assertEquals(Lifecycle.ACTIVE, decided.state().lifecycle());
  }

  @Test
  void theInputsOfTheCallBecomeAFactWithTheNames() {
    List<String> names = List.of("pedido", "valor");

    Change<ProcessRun> received = activeRun()
        .project(new InputsReceived(names), bySystem(EVENT));

    assertEquals(List.of(
        new RunFact.InputsReceived(occurrence("system", EVENT), names)),
        received.facts());
    assertEquals("run.inputs-received.v1", received.facts().get(0).type());
  }

  @Test
  void theClosedRunTellsNeitherAStartNorARace() {
    ProcessRun closed = activeRun().project(END, bySystem("evt-end")).state();

    assertTrue(closed.project(new RunStartTaken(BY_HAND), bySystem("evt-late"))
        .isEmpty());
    assertTrue(closed.project(new EventRaceDecided(RACE), bySystem("evt-late"))
        .isEmpty());
  }

  @Test
  void theWaitThatLostTheRaceLeavesWithItsOwnReason() {
    ProcessRun waiting = activeRun()
        .project(new SignalWaitStarted(TOKEN_1, "prazo", "Prazo",
            Optional.of("Pago"), Optional.empty()), bySystem("evt-wait"))
        .state();

    Change<ProcessRun> withdrawn = waiting.project(new StepWithdrawn(TOKEN_1,
        "prazo", "Prazo", StepWithdrawn.Reason.EVENT_RACE_LOST),
        bySystem(EVENT));

    assertEquals(
        List.of(new RunFact.SignalWaitWithdrawn(occurrence("system", EVENT),
            "token-1", "event_race_lost")),
        withdrawn.facts());
  }

  @Test
  void aStartAndABranchNeedAnAddressAndAName() {
    Optional<String> none = Optional.empty();

    assertThrows(RuntimeException.class,
        () -> new StartTaken(" ", "Pedido", none, none));
    assertThrows(RuntimeException.class,
        () -> new StartTaken("pedido", " ", none, none));
    assertThrows(RuntimeException.class, () -> new Branch(" ", "Prazo"));
    assertThrows(RuntimeException.class, () -> new Branch("prazo", null));
  }
}
