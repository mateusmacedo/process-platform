package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Guarda o desfecho que a pessoa deu a cada sugestão, um só por sugestão. */
public interface SuggestionResolutions {

  /**
   * Grava o desfecho; {@code false} quando a sugestão já tem um ou não existe
   * mais.
   */
  Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id,
      RecordedResolution resolution);

  /** O desfecho gravado, ou um item nulo quando não há. */
  Uni<RecordedResolution> resolutionOf(WorkspaceId workspace, SuggestionId id);
}
