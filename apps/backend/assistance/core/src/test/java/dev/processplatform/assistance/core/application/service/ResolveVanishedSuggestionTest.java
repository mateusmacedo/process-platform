package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import io.smallrye.mutiny.Uni;

/** A sugestão que some entre a leitura e a escrita do desfecho. */
class ResolveVanishedSuggestionTest {

  private final Scenario scenario = new Scenario();

  @Test
  void answersNotFoundWhenTheSuggestionVanishesBeforeTheWrite() {
    Suggestion pending = scenario.pending();
    ResolveSuggestion useCase = new ResolveSuggestion(scenario.grants,
        scenario.store, vanished(), scenario.clock);

    var resolving = useCase.execute(new ResolveSuggestion.Command(
        Scenario.WORKSPACE, pending.id(), SuggestionResolution.APPLIED, null));

    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(resolving));

    assertEquals(AssistanceError.Code.NOT_FOUND, error.code());
  }

  /** A escrita é recusada e não há desfecho a ler. */
  private static SuggestionResolutions vanished() {
    return new SuggestionResolutions() {
      @Override
      public Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id,
          RecordedResolution resolution) {
        return Uni.createFrom().item(false);
      }

      @Override
      public Uni<RecordedResolution> resolutionOf(WorkspaceId workspace,
          SuggestionId id) {
        return Uni.createFrom().nullItem();
      }
    };
  }
}
