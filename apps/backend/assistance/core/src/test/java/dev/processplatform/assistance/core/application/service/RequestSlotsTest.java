package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.support.MovingClock;

class RequestSlotsTest {

  private static final Instant DEADLINE = Scenario.NOW.plusSeconds(120);

  private final InMemoryOpenRequests store = new InMemoryOpenRequests();
  private final MovingClock clock = new MovingClock(Scenario.NOW);
  private final ReserveRequestSlot reserve = new ReserveRequestSlot(store,
      clock);
  private final ReleaseRequestSlot release = new ReleaseRequestSlot(store,
      clock);

  @Test
  void reservesUpToThreeSlotsForEachPerson() {
    reserve("a");
    reserve("b");
    reserve("c");

    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> reserve("d"));

    assertEquals(AssistanceError.Code.TOO_MANY_SUGGESTIONS, refused.code());
    assertEquals(Set.of(id("a"), id("b"), id("c")), open());
  }

  @Test
  void writesNothingToReserveTheSameRequestAgain() {
    reserve("a");
    reserve("a");

    assertEquals(1, store.saves());
  }

  @Test
  void reservesAfterLosingFourDisputes() {
    store.loseDisputes(4);

    reserve("a");

    assertEquals(5, store.saves());
    assertEquals(Set.of(id("a")), open());
    assertTrue(store.givenUp().isEmpty());
  }

  @Test
  void failsAndReportsTheDisputeWhenTheReservationLosesFiveTimes() {
    store.loseDisputes(5);

    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> reserve("a"));

    assertEquals(AssistanceError.Code.SUGGESTION_SLOT_BUSY, refused.code());

    assertEquals(5, store.saves());
    assertEquals(List.of(new InMemoryOpenRequests.GivenUp(Scenario.WORKSPACE,
        id("a"), 5)), store.givenUp());
  }

  @Test
  void releasesTheSlotAfterLosingADispute() {
    reserve("a");
    store.loseDisputes(1);

    release("a");

    assertTrue(open().isEmpty());
    assertTrue(store.givenUp().isEmpty());
  }

  @Test
  void leavesTheSlotToItsDeadlineAndReportsTheDisputeAfterFiveLosses() {
    reserve("a");
    store.loseDisputes(5);

    release("a");

    assertEquals(6, store.saves());
    assertEquals(Set.of(id("a")), open());
    assertEquals(List.of(new InMemoryOpenRequests.GivenUp(Scenario.WORKSPACE,
        id("a"), 5)), store.givenUp());
  }

  @Test
  void writesNothingToReleaseWhatWasNeverReserved() {
    release("a");

    assertEquals(0, store.saves());
  }

  private void reserve(String suggestion) {
    awaitResult(reserve.execute(new ReserveRequestSlot.Command(
        Scenario.WORKSPACE, FakeGrants.ANA, id(suggestion), DEADLINE)));
  }

  private void release(String suggestion) {
    awaitResult(release.execute(new ReleaseRequestSlot.Command(
        Scenario.WORKSPACE, FakeGrants.ANA, id(suggestion))));
  }

  private Set<SuggestionId> open() {
    return store.deadlines(Scenario.WORKSPACE, FakeGrants.ANA).keySet();
  }

  private static SuggestionId id(String value) {
    return new SuggestionId(value);
  }
}
