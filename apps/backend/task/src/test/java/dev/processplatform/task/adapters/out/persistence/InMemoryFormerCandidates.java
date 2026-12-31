package dev.processplatform.task.adapters.out.persistence;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.FormerCandidates;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** Segue o contrato da porta; a leitura de verdade é a do DynamoDB. */
@Mock
@ApplicationScoped
public class InMemoryFormerCandidates implements FormerCandidates {

  private final Map<String, TaskCandidates> stored = new ConcurrentHashMap<>();

  public void clear() {
    stored.clear();
  }

  public void add(TaskId task, TaskCandidates former) {
    stored.put(task.value(), former);
  }

  @Override
  public Uni<TaskCandidates> until(WorkspaceId workspace, TaskId task,
      Instant reassignedAt) {
    return Uni.createFrom()
        .item(stored.getOrDefault(task.value(), TaskCandidates.nobody()));
  }
}
