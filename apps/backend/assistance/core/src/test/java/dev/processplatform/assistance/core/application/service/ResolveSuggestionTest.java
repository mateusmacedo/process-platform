package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.ResolutionReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import io.smallrye.mutiny.Uni;

class ResolveSuggestionTest {

  private static final ValidationTally TALLY = new ValidationTally(1, 2);

  private final Scenario scenario = new Scenario();
  private final ResolveSuggestion useCase = useCaseWith(scenario.store);

  @ParameterizedTest
  @EnumSource(SuggestionResolution.class)
  void storesTheOutcomeWithTheCountOfTheValidationAndTheTime(
      SuggestionResolution resolution) {
    Suggestion pending = scenario.pending();

    resolve(useCase, pending.id(), resolution, TALLY);

    assertEquals(new RecordedResolution(resolution, TALLY, Scenario.NOW),
        storedResolution(pending.id()));
  }

  @Test
  void storesAnOutcomeThatValidatedNothing() {
    Suggestion pending = scenario.pending();

    resolve(useCase, pending.id(), SuggestionResolution.DISCARDED, null);

    assertNull(storedResolution(pending.id()).validation());
  }

  @Test
  void reportsTheNewOutcomeWithTheIntentOfTheRequest() {
    Suggestion pending = scenario.pending();

    ResolutionReport report = resolve(useCase, pending.id(),
        SuggestionResolution.APPLIED, TALLY);

    assertEquals(new ResolutionReport(pending.id(),
        SuggestionIntent.EDIT_BRANCH, SuggestionResolution.APPLIED, TALLY,
        true), report);
  }

  @Test
  void reportsNothingNewWhenTheSameOutcomeRepeats() {
    Suggestion pending = scenario.pending();
    resolve(useCase, pending.id(), SuggestionResolution.APPLIED, TALLY);

    ResolutionReport repeated = resolve(useCase, pending.id(),
        SuggestionResolution.APPLIED, TALLY);

    assertFalse(repeated.recorded());
  }

  @Test
  void keepsTheFirstRecordWhenTheRepetitionCountsSomethingElse() {
    Suggestion pending = scenario.pending();
    resolve(useCase, pending.id(), SuggestionResolution.APPLIED, TALLY);

    resolve(useCase, pending.id(), SuggestionResolution.APPLIED,
        new ValidationTally(9, 9));

    assertEquals(TALLY, storedResolution(pending.id()).validation());
  }

  @Test
  void refusesAnotherOutcomeForTheSameSuggestion() {
    Suggestion pending = scenario.pending();
    resolve(useCase, pending.id(), SuggestionResolution.APPLIED, TALLY);

    assertRefused(AssistanceError.Code.RESOLUTION_CONFLICT, useCase,
        pending.id(), SuggestionResolution.DISCARDED);

    assertEquals(SuggestionResolution.APPLIED,
        storedResolution(pending.id()).resolution());
  }

  @Test
  void treatsTheSameOutcomeWrittenAtTheSameTimeAsARepetition() {
    Suggestion pending = scenario.pending();
    ResolveSuggestion racing = useCaseWith(
        beatenBy(SuggestionResolution.APPLIED));

    ResolutionReport report = resolve(racing, pending.id(),
        SuggestionResolution.APPLIED, TALLY);

    assertFalse(report.recorded());
  }

  @Test
  void refusesAnotherOutcomeWrittenAtTheSameTime() {
    Suggestion pending = scenario.pending();
    ResolveSuggestion racing = useCaseWith(
        beatenBy(SuggestionResolution.OBSOLETE));

    assertRefused(AssistanceError.Code.RESOLUTION_CONFLICT, racing,
        pending.id(), SuggestionResolution.APPLIED);

    assertEquals(SuggestionResolution.OBSOLETE,
        storedResolution(pending.id()).resolution());
  }

  @Test
  void recordsEvenWithTheSwitchOff() {
    Suggestion pending = scenario.pending();
    scenario.store.seed(
        Scenario.disabled(Scenario.enabled(Scenario.WORKSPACE), Scenario.NOW));

    assertTrue(resolve(useCase, pending.id(), SuggestionResolution.APPLIED,
        TALLY).recorded());
  }

  @Test
  void refusesSomeoneWhoReadsButDidNotAsk() {
    Suggestion pending = scenario.pending();
    scenario.grants
        .allow(Scenario.WORKSPACE, AssistancePermission.READ_SUGGESTIONS,
            pending.intent().permission())
        .actAs(FakeGrants.BRUNO);

    assertRefused(AssistanceError.Code.FORBIDDEN, useCase, pending.id(),
        SuggestionResolution.APPLIED);

    assertNull(storedResolution(pending.id()));
  }

  @Test
  void hidesTheSuggestionFromSomeoneWhoCannotRead() {
    Suggestion pending = scenario.pending();
    scenario.grants.allow(Scenario.WORKSPACE, new AssistancePermission[0])
        .actAs(FakeGrants.BRUNO);

    assertRefused(AssistanceError.Code.NOT_FOUND, useCase, pending.id(),
        SuggestionResolution.APPLIED);

    assertNull(storedResolution(pending.id()));
  }

  @Test
  void refusesASuggestionThatDoesNotExist() {
    assertRefused(AssistanceError.Code.NOT_FOUND, useCase,
        new SuggestionId("outra"), SuggestionResolution.APPLIED);
  }

  private ResolveSuggestion useCaseWith(SuggestionResolutions resolutions) {
    return new ResolveSuggestion(scenario.grants, scenario.store, resolutions,
        scenario.clock);
  }

  /** Outra execução grava o desfecho dela logo antes desta escrever. */
  private SuggestionResolutions beatenBy(SuggestionResolution first) {
    return new SuggestionResolutions() {
      @Override
      public Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id,
          RecordedResolution resolution) {
        return scenario.store
            .resolve(workspace, id,
                new RecordedResolution(first, null, Scenario.NOW))
            .flatMap(written -> scenario.store.resolve(workspace, id,
                resolution));
      }

      @Override
      public Uni<RecordedResolution> resolutionOf(WorkspaceId workspace,
          SuggestionId id) {
        return scenario.store.resolutionOf(workspace, id);
      }
    };
  }

  private static ResolutionReport resolve(ResolveSuggestion using,
      SuggestionId id, SuggestionResolution resolution,
      ValidationTally validation) {
    return awaitResult(using.execute(new ResolveSuggestion.Command(
        Scenario.WORKSPACE, id, resolution, validation)));
  }

  private RecordedResolution storedResolution(SuggestionId id) {
    return awaitResult(
        scenario.store.resolutionOf(Scenario.WORKSPACE, id));
  }

  private static void assertRefused(AssistanceError.Code expected,
      ResolveSuggestion using, SuggestionId id,
      SuggestionResolution resolution) {
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> resolve(using, id, resolution, TALLY));
    assertEquals(expected, error.code());
  }
}
