package dev.processplatform.assistance.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.DraftSnapshot;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ProcessDrafts;
import io.smallrye.mutiny.Uni;

/** Os rascunhos como o {@code process} responderia, sem rede. */
public final class InMemoryDrafts implements ProcessDrafts {

  private final Map<String, DraftSnapshot> drafts = new HashMap<>();
  private boolean forbidden;
  private boolean down;

  public void put(WorkspaceId workspace, String processId,
      DraftSnapshot draft) {
    drafts.put(workspace.value() + "#" + processId, draft);
  }

  /** O {@code process} passa a recusar a leitura da pessoa. */
  public void forbid() {
    forbidden = true;
  }

  /** O {@code process} deixa de responder. */
  public void takeDown() {
    down = true;
  }

  @Override
  public Uni<DraftSnapshot> read(WorkspaceId workspace, String processId) {
    if (down) {
      return Uni.createFrom()
          .failure(new IllegalStateException("process down"));
    }
    if (forbidden) {
      return Uni.createFrom().failure(AssistanceError.forbidden());
    }
    DraftSnapshot draft = drafts.get(workspace.value() + "#" + processId);
    return draft == null
        ? Uni.createFrom().failure(AssistanceError.notFound())
        : Uni.createFrom().item(draft);
  }
}
