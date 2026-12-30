package dev.processplatform.assistance.core.domain.port.out;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** As sugestões de um workspace que ainda aguardam. */
public interface PendingSuggestions {

  Uni<List<Suggestion>> pendingIn(WorkspaceId workspace);
}
