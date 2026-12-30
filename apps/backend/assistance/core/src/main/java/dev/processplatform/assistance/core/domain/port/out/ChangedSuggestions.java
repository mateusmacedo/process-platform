package dev.processplatform.assistance.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** As sugestões de um workspace que mudaram depois de um cursor. */
public interface ChangedSuggestions {

  /**
   * Sem cursor, devolve só o cursor de agora. Falha com {@code invalid_input}
   * no cursor malformado e com {@code changes_cursor_expired} no antigo demais.
   */
  Uni<SuggestionChanges> after(WorkspaceId workspace, Optional<String> cursor);
}
