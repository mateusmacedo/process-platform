package dev.processplatform.assistance.adapters.in.rest;

import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationTask;
import dev.processplatform.assistance.core.application.service.FakeExplainedTasks;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedTasks;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As tarefas, sem chamar o task. */
@Mock
@ApplicationScoped
public class StubExplainedTasks implements ExplainedTasks {

  private FakeExplainedTasks fake = new FakeExplainedTasks();

  public void clear() {
    fake = new FakeExplainedTasks();
  }

  public FakeExplainedTasks fake() {
    return fake;
  }

  @Override
  public Uni<PathExplanationTask> read(WorkspaceId workspace, String taskId) {
    return fake.read(workspace, taskId);
  }

  @Override
  public Uni<PathExplanationPage<PathExplanationTask>> openOf(
      WorkspaceId workspace, String boardId, Optional<String> cursor) {
    return fake.openOf(workspace, boardId, cursor);
  }
}
