package dev.processplatform.assistance.core.application.service;

import java.util.List;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.CancellationReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import io.smallrye.mutiny.Uni;

class CancelSuggestionTest {

  private final Scenario scenario = new Scenario();
  private final CancelSuggestion useCase = useCaseWith(scenario.store);

  @Test
  void endsTheSuggestionAndErasesWhatThePersonWrote() {
    Suggestion pending = scenario.pending();

    Suggestion cancelled = cancel(useCase, pending.id());

    assertEquals(SuggestionStatus.CANCELLED, cancelled.status());
    assertNull(scenario.store.stored(Scenario.WORKSPACE, pending.id())
        .material());
  }

  @Test
  void discardsThePartsOfTheCancelledSuggestion() {
    Suggestion pending = scenario.pending();

    cancel(useCase, pending.id());

    assertEquals(List.of(pending.id()), scenario.store.discarded());
  }

  @Test
  void reportsThatTheOwnerCancelled() {
    CancellationReport report = report(useCase, scenario.pending().id());

    assertEquals(report.suggestion().person(), report.cancelledBy());
    assertFalse(report.cancelledByAnotherPerson());
  }

  @Test
  void changesNothingInASuggestionThatAlreadyEnded() {
    Suggestion failed = scenario.pending()
        .failed(SuggestionFailure.MODEL_REFUSED);
    scenario.store.seed(failed);

    CancellationReport report = report(useCase, failed.id());

    assertEquals(failed, report.suggestion());
    assertNull(report.cancelledBy());
    assertFalse(report.cancelledByAnotherPerson());
  }

  @Test
  void showsTheOutcomeThatCameFirst() {
    Suggestion pending = scenario.pending();
    Suggestion failed = pending.failed(SuggestionFailure.OUT_OF_CONTRACT);
    scenario.store.seed(failed);
    CancelSuggestion racing = useCaseWith(
        new StaleSuggestions(scenario.store, pending));

    CancellationReport report = report(racing, pending.id());

    assertEquals(failed, report.suggestion());
    assertNull(report.cancelledBy());
    assertFalse(report.cancelledByAnotherPerson());
  }

  @Test
  void cancelsEvenWithTheSwitchOff() {
    Suggestion pending = scenario.pending();
    scenario.store.seed(
        Scenario.disabled(Scenario.enabled(Scenario.WORKSPACE), Scenario.NOW));

    assertEquals(SuggestionStatus.CANCELLED,
        cancel(useCase, pending.id()).status());
  }

  @Test
  void hidesTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    scenario.grants.actAs(FakeGrants.BRUNO);

    assertNotFound(pending.id());
    assertTrue(scenario.store.stored(Scenario.WORKSPACE, pending.id())
        .isPending());
  }

  @Test
  void refusesASuggestionThatDoesNotExist() {
    assertNotFound(new SuggestionId("outra"));
  }

  private CancelSuggestion useCaseWith(Suggestions suggestions) {
    return new CancelSuggestion(scenario.grants, scenario.store, suggestions,
        scenario.openRequests, scenario.clock);
  }

  private static Suggestion cancel(CancelSuggestion using, SuggestionId id) {
    return report(using, id).suggestion();
  }

  private static CancellationReport report(CancelSuggestion using,
      SuggestionId id) {
    return awaitResult(using.execute(
        new CancelSuggestion.Command(Scenario.WORKSPACE, id)));
  }

  private void assertNotFound(SuggestionId id) {
    Uni<CancellationReport> refused = useCase
        .execute(new CancelSuggestion.Command(Scenario.WORKSPACE, id));
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(refused));
    assertEquals(AssistanceError.Code.NOT_FOUND, error.code());
  }
}
