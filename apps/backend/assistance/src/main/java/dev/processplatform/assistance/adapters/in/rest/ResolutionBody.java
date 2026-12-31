package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.ResolveSuggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;

/** O corpo do desfecho de uma sugestão. */
public record ResolutionBody(String resolution, Validation validation) {

  public record Validation(Integer errors, Integer warnings) {
  }

  ResolveSuggestion.Command toCommand(String workspaceId,
      String suggestionId) {
    SuggestionResolution informed = SuggestionResolution.of(resolution)
        .orElseThrow(() -> AssistanceError.invalidField("resolution",
            "Desfecho desconhecido."));
    return new ResolveSuggestion.Command(new WorkspaceId(workspaceId),
        new SuggestionId(suggestionId), informed, tally());
  }

  private ValidationTally tally() {
    if (validation == null) {
      return null;
    }
    if (isNotACount(validation.errors())
        || isNotACount(validation.warnings())) {
      throw AssistanceError.invalidField("validation",
          "Informe as contagens de erros e de avisos, sem valor negativo.");
    }
    return new ValidationTally(validation.errors(), validation.warnings());
  }

  private static boolean isNotACount(Integer given) {
    return given == null || given < 0;
  }
}
