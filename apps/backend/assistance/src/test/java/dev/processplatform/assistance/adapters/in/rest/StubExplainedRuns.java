package dev.processplatform.assistance.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.PathExplanationFact;
import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationRun;
import dev.processplatform.assistance.core.application.service.FakeExplainedRuns;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedRuns;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As execuções, sem chamar o run. */
@Mock
@ApplicationScoped
public class StubExplainedRuns implements ExplainedRuns {

  private FakeExplainedRuns fake = new FakeExplainedRuns();

  public void clear() {
    fake = new FakeExplainedRuns();
  }

  public FakeExplainedRuns fake() {
    return fake;
  }

  @Override
  public Uni<Optional<String>> latestOf(WorkspaceId workspace, String cardId) {
    return fake.latestOf(workspace, cardId);
  }

  @Override
  public Uni<PathExplanationRun> view(WorkspaceId workspace, String runId) {
    return fake.view(workspace, runId);
  }

  @Override
  public Uni<PathExplanationPage<PathExplanationFact>> timeline(
      WorkspaceId workspace, String runId, Optional<String> cursor) {
    return fake.timeline(workspace, runId, cursor);
  }
}
