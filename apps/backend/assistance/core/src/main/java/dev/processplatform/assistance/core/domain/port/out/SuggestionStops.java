package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Grava o pedido de parada, que quem responde lê entre um passo e outro. */
public interface SuggestionStops {

  /** {@code false} quando a sugestão não aguarda mais. Repetir não muda nada. */
  Uni<Boolean> requestStop(WorkspaceId workspace, SuggestionId id);
}
