package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.StopReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.port.out.SuggestionStops;
import io.smallrye.mutiny.Uni;

class StopSuggestionTest {

  private final Scenario scenario = new Scenario();
  private final Suggestion pending = scenario.pending();
  private final List<SuggestionId> stopped = new ArrayList<>();
  private final SuggestionStops stops = (workspace, id) -> {
    stopped.add(id);
    return Uni.createFrom().item(true);
  };

  @Test
  void asksTheSuggestionOfTheOwnerToStop() {
    StopReport report = stop(stops);

    assertEquals(List.of(pending.id()), stopped);
    assertEquals(FakeGrants.ANA, report.stoppedBy());
    assertFalse(report.stoppedByAnotherPerson());
  }

  @Test
  void treatsAsUnknownTheSuggestionThatAnotherPersonMayNotCancel() {
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.READ_SUGGESTIONS,
        AssistancePermission.UPDATE_PROCESSES).actAs(FakeGrants.BRUNO);

    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> stop(stops));

    assertEquals(AssistanceError.Code.NOT_FOUND, refused.code());
    assertTrue(stopped.isEmpty());
  }

  @Test
  void letsWhoManagesSuggestionsStopTheOneOfAnotherPerson() {
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.READ_SUGGESTIONS,
        AssistancePermission.MANAGE_SUGGESTIONS,
        AssistancePermission.UPDATE_PROCESSES).actAs(FakeGrants.BRUNO);

    StopReport report = stop(stops);

    assertEquals(List.of(pending.id()), stopped);
    assertTrue(report.stoppedByAnotherPerson());
  }

  @Test
  void asksNothingOfASuggestionThatAlreadyEnded() {
    scenario.store.seed(pending.cancelled());

    StopReport report = stop(stops);

    assertTrue(stopped.isEmpty());
    assertNull(report.stoppedBy());
    assertEquals(SuggestionStatus.CANCELLED, report.suggestion().status());
  }

  @Test
  void asksNothingAfterTheDeadline() {
    scenario.clock.advance(Duration.ofMinutes(2));

    StopReport report = stop(stops);

    assertTrue(stopped.isEmpty());
    assertNull(report.stoppedBy());
    assertEquals(SuggestionStatus.FAILED, report.suggestion().status());
  }

  @Test
  void showsTheOutcomeThatCameBeforeTheStopWasWritten() {
    StopReport report = stop((workspace, id) -> {
      scenario.store.seed(pending.cancelled());
      return Uni.createFrom().item(false);
    });

    assertNull(report.stoppedBy());
    assertEquals(SuggestionStatus.CANCELLED, report.suggestion().status());
  }

  @Test
  void stopsEvenWithTheSwitchOff() {
    scenario.store.seed(
        Scenario.disabled(Scenario.enabled(Scenario.WORKSPACE), Scenario.NOW));

    stop(stops);

    assertEquals(List.of(pending.id()), stopped);
  }

  private StopReport stop(SuggestionStops port) {
    return awaitResult(new StopSuggestion(scenario.grants, scenario.store,
        scenario.store, port, scenario.clock).execute(
            new StopSuggestion.Command(Scenario.WORKSPACE, pending.id())));
  }
}
