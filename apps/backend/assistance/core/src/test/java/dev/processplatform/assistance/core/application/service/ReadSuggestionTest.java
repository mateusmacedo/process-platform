package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.inference.domain.model.InferenceProvider;
import io.smallrye.mutiny.Uni;

class ReadSuggestionTest {

  private final Scenario scenario = new Scenario();
  private final ReadSuggestion useCase = new ReadSuggestion(scenario.grants,
      scenario.store, scenario.store, scenario.clock);

  @Test
  void readsTheSuggestionWhileItWaits() {
    Suggestion pending = scenario.pending();

    assertEquals(pending, read(pending));
  }

  @Test
  void readsThePendingSuggestionPastItsDeadlineAsFailed() {
    Suggestion pending = scenario.pending();
    scenario.clock.advance(Duration.ofMinutes(2));

    Suggestion seen = read(pending);

    assertEquals(SuggestionStatus.FAILED, seen.status());
    assertEquals(SuggestionFailure.TIMED_OUT, seen.failure());
    assertNull(seen.material());
  }

  @Test
  void saysThatASuggestionPastItsValidityExpired() {
    Suggestion failed = scenario.pending()
        .failed(SuggestionFailure.MODEL_REFUSED);
    scenario.store.seed(failed);
    scenario.clock.advance(Duration.ofHours(1));

    Suggestion seen = read(failed);

    assertEquals(SuggestionStatus.EXPIRED, seen.status());
    assertNull(seen.failure());
  }

  @Test
  void hidesTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    scenario.grants.actAs(FakeGrants.BRUNO);

    assertRefused(AssistanceError.Code.NOT_FOUND, Scenario.WORKSPACE,
        pending.id());
  }

  @Test
  void refusesTheIdOfAnotherWorkspace() {
    Suggestion pending = scenario.pending();
    scenario.grants.allow(Scenario.OTHER_WORKSPACE,
        AssistancePermission.UPDATE_PROCESSES);
    scenario.store.seed(Scenario.enabled(Scenario.OTHER_WORKSPACE));

    assertRefused(AssistanceError.Code.NOT_FOUND, Scenario.OTHER_WORKSPACE,
        pending.id());
  }

  @Test
  void refusesWhoLostThePermissionAfterAsking() {
    Suggestion pending = scenario.pending();
    scenario.grants.allow(Scenario.WORKSPACE);

    assertRefused(AssistanceError.Code.FORBIDDEN, Scenario.WORKSPACE,
        pending.id());
  }

  @Test
  void refusesWhenTheSwitchWasTurnedOffAfterTheRequest() {
    Suggestion pending = scenario.pending();
    turnOff();

    assertRefused(AssistanceError.Code.ASSISTANCE_DISABLED,
        Scenario.WORKSPACE, pending.id());
  }

  @Test
  void doesNotBringBackAnOldSuggestionWhenTheSwitchIsTurnedOnAgain() {
    Suggestion pending = scenario.pending();
    AssistanceSettings off = turnOff();
    scenario.clock.advance(Duration.ofSeconds(10));
    scenario.store.seed(off.change(true, InferenceProvider.OPENAI,
        off.revision(), FakeGrants.ANA, scenario.clock.instant()));

    assertEquals(SuggestionStatus.EXPIRED, read(pending).status());
  }

  private AssistanceSettings turnOff() {
    AssistanceSettings off = Scenario.disabled(
        Scenario.enabled(Scenario.WORKSPACE), scenario.clock.instant());
    scenario.store.seed(off);
    return off;
  }

  private Suggestion read(Suggestion suggestion) {
    return awaitResult(useCase.execute(new ReadSuggestion.Command(
        Scenario.WORKSPACE, suggestion.id())));
  }

  private void assertRefused(AssistanceError.Code expected,
      WorkspaceId workspace, SuggestionId id) {
    Uni<Suggestion> refused = useCase
        .execute(new ReadSuggestion.Command(workspace, id));
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(refused));
    assertEquals(expected, error.code());
  }
}
