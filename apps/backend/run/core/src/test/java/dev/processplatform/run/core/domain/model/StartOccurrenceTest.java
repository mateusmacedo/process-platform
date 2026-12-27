package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StartPoint;

/** A ocorrência de um Início, a execução que ela pede e no que ela deu. */
class StartOccurrenceTest {

  private static final StartSubscription START = StartSamples.byMessage("s-1",
      "pedido");

  @Test
  void theSameOccurrenceAsksForTheSameRunAndAnotherOneDoesNot() {
    StartOccurrence first = occurrence(START, "m-1", Map.of("numero", 7));
    StartOccurrence again = occurrence(START, "m-1");
    StartOccurrence other = occurrence(START, "m-2");

    assertEquals("b-1/k-buy/s-1/m-1", first.id());
    assertEquals(first.id(), StartOccurrence.idOf(StartSamples.BOARD, "k-buy",
        "s-1", "m-1"));
    assertEquals(first.run(), again.run());
    assertNotEquals(first.run(), other.run());
  }

  @Test
  void theSameIdInAnotherWorkspaceAsksForAnotherRun() {
    StartBinding binding = StartSamples.binding(START);
    StartBinding elsewhere = new StartBinding(new WorkspaceId("w-2"),
        binding.board(), binding.binding(), binding.process(),
        binding.processName(), binding.activatedAt(), binding.starts());
    StartOccurrence here = occurrence(START, "m-1");
    StartOccurrence there = new StartOccurrence(elsewhere, START, "m-1",
        ACTIVATED, Map.of(), CausalChain.person());

    assertEquals(here.id(), there.id());
    assertNotEquals(here.run(), there.run());
  }

  @Test
  void theRunBeginsAtTheStartWithTheValuesAndTheTitleDoesNotHaveThem() {
    StartOccurrence occurrence = occurrence(START, "m-1",
        Map.of("numero", 7341));

    assertEquals(new StartPoint.Triggered("s-1", "def-s-1",
        Map.of("numero", 7341)), occurrence.point());
    assertEquals("Compras: Início s-1", occurrence.title());
  }

  @Test
  void theCauseIsRequired() {
    assertThrows(IllegalArgumentException.class,
        () -> occurrence(START, " "));
  }

  @Test
  void theRepeatedOccurrenceTellsTheRunAndTheTimeOfTheFirst() {
    RecordedStart known = new RecordedStart("b-1/k-buy/s-1/m-1",
        new RunId("r-9"), ACTIVATED.minusSeconds(60));

    StartFiring firing = StartFiring.repeated(occurrence(START, "m-1"), known);

    assertTrue(firing.started());
    assertEquals(Optional.of(new RunId("r-9")), firing.run());
    assertEquals(ACTIVATED.minusSeconds(60), firing.occurrence().at());
  }

  @Test
  void onlyTheFiredAndTheRepeatedHaveARun() {
    StartOccurrence occurrence = occurrence(START, "m-1");
    StartFiring refused = StartFiring.refused(occurrence,
        StartRefusal.VERSION_INACTIVE);
    StartFiring held = StartFiring.held(occurrence, new StartKeyHolder(
        new StartKey("p-buy", "key-pedido", "Pedido", "abc"),
        new RunId("r-9"), ACTIVATED));

    assertTrue(StartFiring.fired(occurrence).started());
    assertFalse(refused.started());
    assertEquals(Optional.empty(), refused.run());
    assertFalse(held.started());
    assertEquals(Optional.empty(), held.run());
  }

  @Test
  void theMessageTellsTheRunItStartedNowOrBefore() {
    StartOccurrence occurrence = occurrence(START, "m-1");
    RecordedStart known = new RecordedStart(occurrence.id(), new RunId("r-9"),
        ACTIVATED);

    assertEquals(Optional.of(occurrence.run()),
        MessageStart.now(StartFiring.fired(occurrence)).run());
    assertEquals(Optional.of(new RunId("r-9")),
        MessageStart.before(known).run());
    assertEquals(Optional.empty(), MessageStart.now(
        StartFiring.refused(occurrence, StartRefusal.CHAIN_TOO_DEEP)).run());
  }
}
