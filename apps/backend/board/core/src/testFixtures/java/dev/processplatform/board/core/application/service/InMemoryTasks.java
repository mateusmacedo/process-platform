package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Responde pelo serviço {@code task}: a tarefa guardada, ou nenhuma, e conta
 * as consultas, para o teste conferir quando o {@code board} consulta.
 */
public class InMemoryTasks implements Tasks {

  private final Map<TaskId, ProcessTask> tasks = new ConcurrentHashMap<>();
  private final List<TaskId> asked = new ArrayList<>();
  private RuntimeException failure;

  public void put(ProcessTask task) {
    tasks.put(task.id(), task);
  }

  /** As consultas seguintes falham, como o serviço que não responde. */
  public void failWith(RuntimeException failure) {
    this.failure = failure;
  }

  public List<TaskId> asked() {
    return List.copyOf(asked);
  }

  @Override
  public Uni<ProcessTask> find(WorkspaceId workspace, TaskId task) {
    asked.add(task);
    if (failure != null) {
      return Uni.createFrom().failure(failure);
    }
    return Uni.createFrom().item(tasks.get(task));
  }
}
