package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.assistance.core.application.service.FakeExplainedVersions;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedVersions;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** A versão publicada, sem chamar o process. */
@Mock
@ApplicationScoped
public class StubExplainedVersions implements ExplainedVersions {

  private FakeExplainedVersions fake = new FakeExplainedVersions();

  public void clear() {
    fake = new FakeExplainedVersions();
  }

  public FakeExplainedVersions fake() {
    return fake;
  }

  @Override
  public Uni<Graph> read(WorkspaceId workspace, String processId,
      int version) {
    return fake.read(workspace, processId, version);
  }
}
