package dev.playground.task.core.application.service;

import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.TaskPermission;
import dev.playground.task.core.domain.port.out.Grants;
import dev.playground.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

/**
 * Lê a tarefa do workspace com a permissão {@code tasks:read}; a de outro
 * workspace, ou a que não existe, responde {@code not_found}.
 */
public final class ViewTask {

  private final Grants grants;
  private final Tasks tasks;

  public ViewTask(Grants grants, Tasks tasks) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
  }

  public Uni<HumanTask> execute(TaskTarget target) {
    Objects.requireNonNull(target, "target");
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> TaskLookup.require(tasks, target.workspace(),
            target.task()));
  }
}
