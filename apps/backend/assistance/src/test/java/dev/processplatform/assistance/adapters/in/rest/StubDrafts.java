package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.InMemoryDrafts;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.DraftSnapshot;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ProcessDrafts;
import dev.processplatform.process.graph.domain.model.Graph;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O rascunho do processo, sem chamar o process. A falha programada serve para
 * conferir como cada erro do núcleo sai pela borda HTTP.
 */
@Mock
@ApplicationScoped
public class StubDrafts implements ProcessDrafts {

  private InMemoryDrafts drafts = seeded();
  private AssistanceError failure;

  public void clear() {
    drafts = seeded();
    failure = null;
  }

  public void draft(Graph design) {
    drafts.put(Scenario.WORKSPACE, Scenario.PROCESS,
        new DraftSnapshot(Scenario.REVISION, design));
  }

  public void failWith(AssistanceError error) {
    failure = error;
  }

  @Override
  public Uni<DraftSnapshot> read(WorkspaceId workspace, String processId) {
    return failure == null
        ? drafts.read(workspace, processId)
        : Uni.createFrom().failure(failure);
  }

  private static InMemoryDrafts seeded() {
    InMemoryDrafts drafts = new InMemoryDrafts();
    drafts.put(Scenario.WORKSPACE, Scenario.PROCESS,
        new DraftSnapshot(Scenario.REVISION, Purchase.graph()));
    return drafts;
  }
}
