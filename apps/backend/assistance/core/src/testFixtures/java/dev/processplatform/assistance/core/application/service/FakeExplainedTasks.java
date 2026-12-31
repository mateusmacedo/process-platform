package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationTask;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedTasks;
import io.smallrye.mutiny.Uni;

/**
 * As tarefas no {@code task}: por id, todas do cartão do teste; nas abertas do
 * quadro, a do cartão e a de outro.
 */
public final class FakeExplainedTasks implements ExplainedTasks {

  private final List<String> calls = new ArrayList<>();
  private RuntimeException failure;
  private boolean endlessOpenTasks;

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public void failWith(RuntimeException error) {
    failure = error;
  }

  public void neverEndTheOpenTasks() {
    endlessOpenTasks = true;
  }

  @Override
  public Uni<PathExplanationTask> read(WorkspaceId workspace, String taskId) {
    calls.add("read " + taskId);
    return answer(PathSamples.task(taskId, PathSamples.CARD));
  }

  @Override
  public Uni<PathExplanationPage<PathExplanationTask>> openOf(
      WorkspaceId workspace, String boardId, Optional<String> cursor) {
    calls.add("openOf " + boardId);
    Optional<String> next = endlessOpenTasks
        ? Optional.of("page-" + calls.size())
        : Optional.empty();
    return answer(new PathExplanationPage<>(
        List.of(PathSamples.task(PathSamples.TASK, PathSamples.CARD),
            PathSamples.task("t-9", "c-9")),
        next));
  }

  private <T> Uni<T> answer(T item) {
    return failure == null
        ? Uni.createFrom().item(item)
        : Uni.createFrom().failure(failure);
  }
}
