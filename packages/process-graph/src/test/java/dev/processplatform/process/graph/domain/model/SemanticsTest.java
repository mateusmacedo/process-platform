package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SemanticsTest {

  @Test
  void aVersionWithoutTheAttributeHasTheFirstSemantics() {
    assertEquals(Semantics.FIRST, Semantics.of(null));
    assertEquals(new Semantics(2), Semantics.of(2));
  }

  @Test
  void theTimerWaitsByItselfFromTheCurrentSemanticsOn() {
    assertFalse(Semantics.FIRST.timerWaitsByItself());
    assertTrue(Semantics.CURRENT.timerWaitsByItself());
    assertTrue(new Semantics(3).timerWaitsByItself());
  }

  @Test
  void theEventWaitsForASignalFromTheCurrentSemanticsOn() {
    assertFalse(Semantics.FIRST.eventWaitsForSignal());
    assertTrue(Semantics.CURRENT.eventWaitsForSignal());
    assertTrue(new Semantics(3).eventWaitsForSignal());
  }

  @Test
  void theActivityBlocksRunTheCatalogFromTheThirdSemanticsOn() {
    assertEquals(new Semantics(3), Semantics.CURRENT);
    assertFalse(Semantics.FIRST.runsCatalogActivities());
    assertFalse(new Semantics(2).runsCatalogActivities());
    assertTrue(Semantics.CURRENT.runsCatalogActivities());
    assertTrue(new Semantics(2).subprocessRunsAsChild());
  }

  @Test
  void refusesASemanticsBeforeTheFirst() {
    assertThrows(IllegalArgumentException.class, () -> new Semantics(0));
  }
}
