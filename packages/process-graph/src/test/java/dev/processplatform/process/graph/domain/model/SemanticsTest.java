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
    assertFalse(Semantics.FIRST.runsCatalogActivities());
    assertFalse(new Semantics(2).runsCatalogActivities());
    assertTrue(Semantics.CURRENT.runsCatalogActivities());
    assertTrue(new Semantics(2).subprocessRunsAsChild());
  }

  @Test
  void theErrorEventsRunFromTheFourthSemanticsOn() {
    assertFalse(Semantics.FIRST.runsErrorEvents());
    assertFalse(new Semantics(3).runsErrorEvents());
    assertTrue(new Semantics(4).runsErrorEvents());
    assertTrue(Semantics.CURRENT.runsErrorEvents());
  }

  @Test
  void theHumanTasksAreBriefedFromTheFourthSemanticsOn() {
    assertFalse(new Semantics(3).briefsHumanTasks());
    assertTrue(Semantics.CURRENT.briefsHumanTasks());
  }

  @Test
  void theTasksOpenToCandidatesFromTheFourthSemanticsOn() {
    assertFalse(new Semantics(3).opensTasksToCandidates());
    assertTrue(Semantics.CURRENT.opensTasksToCandidates());
  }

  @Test
  void theBoundariesFireByThemselvesFromTheFifthSemanticsOn() {
    assertFalse(new Semantics(4).boundaryTimersFire());
    assertTrue(new Semantics(5).boundaryTimersFire());
    assertTrue(Semantics.CURRENT.boundaryTimersFire());
    assertFalse(new Semantics(4).boundaryEndsWholeActivity());
    assertTrue(new Semantics(5).boundaryEndsWholeActivity());
    assertTrue(Semantics.CURRENT.boundaryEndsWholeActivity());
  }

  @Test
  void theFlowEventsRunFromTheSixthSemanticsOn() {
    assertEquals(new Semantics(6), Semantics.CURRENT);
    assertFalse(new Semantics(5).runsTerminateEvents());
    assertTrue(Semantics.CURRENT.runsTerminateEvents());
    assertFalse(new Semantics(5).runsTimerEvents());
    assertTrue(Semantics.CURRENT.runsTimerEvents());
  }

  @Test
  void theOutputsOfTheChildReadItsInputsFromTheSixthSemanticsOn() {
    assertFalse(new Semantics(5).childOutputsReadInputs());
    assertTrue(Semantics.CURRENT.childOutputsReadInputs());
  }

  @Test
  void theMessageEventsRunFromTheFourthSemanticsOn() {
    assertFalse(new Semantics(3).runsMessageEvents());
    assertTrue(Semantics.CURRENT.runsMessageEvents());
  }

  @Test
  void refusesASemanticsBeforeTheFirst() {
    assertThrows(IllegalArgumentException.class, () -> new Semantics(0));
  }

  @Test
  void theMessagesCorrelateFromTheFourthSemanticsOn() {
    assertFalse(new Semantics(3).correlatesMessages());
    assertTrue(Semantics.CURRENT.correlatesMessages());
  }

  @Test
  void theAttendedStepsRepeatFromTheFourthSemanticsOn() {
    assertFalse(new Semantics(3).repeatsAttendedSteps());
    assertTrue(Semantics.CURRENT.repeatsAttendedSteps());
  }
}
