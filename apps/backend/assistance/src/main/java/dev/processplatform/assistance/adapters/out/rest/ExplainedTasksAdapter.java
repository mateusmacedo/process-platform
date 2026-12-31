package dev.processplatform.assistance.adapters.out.rest;

import java.util.List;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationTask;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedTasks;

import io.smallrye.mutiny.Uni;

/** Lê as tarefas no {@code task}. */
@ApplicationScoped
public class ExplainedTasksAdapter implements ExplainedTasks {

  private static final String SERVICE = "task";
  private static final String OPEN = "open";

  private final TaskClient client;
  private final ExplanationQueries queries;

  ExplainedTasksAdapter(@RestClient TaskClient client,
      ExplanationQueries queries) {
    this.client = client;
    this.queries = queries;
  }

  @Override
  public Uni<PathExplanationTask> read(WorkspaceId workspace, String taskId) {
    return queries
        .askSource(SERVICE, caller -> client
            .task(caller, workspace.value(), taskId)
            .map(ExplainedTasksAdapter::taskOf));
  }

  @Override
  public Uni<PathExplanationPage<PathExplanationTask>> openOf(
      WorkspaceId workspace, String boardId, Optional<String> cursor) {
    return queries
        .askSource(SERVICE, caller -> client
            .tasks(caller, workspace.value(), OPEN, boardId,
                cursor.orElse(null))
            .map(ExplainedTasksAdapter::pageOf));
  }

  private static PathExplanationPage<PathExplanationTask> pageOf(
      TaskClient.Tasks tasks) {
    return new PathExplanationPage<>(
        tasks.items().stream().map(ExplainedTasksAdapter::taskOf).toList(),
        Optional.ofNullable(tasks.nextCursor()));
  }

  private static PathExplanationTask taskOf(TaskClient.Task task) {
    List<PathExplanationTask.Candidate> candidates = task.candidates() == null
        ? List.of()
        : task.candidates().stream()
            .map(candidate -> new PathExplanationTask.Candidate(
                candidate.kind(), Optional.ofNullable(candidate.id())))
            .toList();
    return new PathExplanationTask(task.taskId(), task.cardId(), task.runId(),
        task.step(), task.stepName(), task.state(), task.eligible(),
        candidates, Optional.ofNullable(task.claim())
            .map(TaskClient.Claim::personId));
  }
}
