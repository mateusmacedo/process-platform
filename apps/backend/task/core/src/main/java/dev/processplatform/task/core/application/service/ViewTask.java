package dev.processplatform.task.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lê a tarefa do workspace, com os dados do processo que ela mostra, com a
 * permissão {@code tasks:read}, se quem pede a vê: responde por ela ou
 * distribui as tarefas ({@code tasks:assign}). A de outro workspace, a que não
 * existe e a que quem pede não vê respondem {@code not_found}.
 *
 * <p>
 * WHY: os dados do processo são lidos só depois de conferir que a pessoa vê a
 * tarefa, e só aqui: as listas não os trazem.
 */
public final class ViewTask {

  /** A tarefa e o que o processo já tinha quando ela abriu. */
  public record Viewed(HumanTask task, ProcessData data) {

    public Viewed {
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(data, "data");
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;

  public ViewTask(Grants grants, People people, Tasks tasks) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
  }

  public Uni<Viewed> execute(TaskTarget target) {
    Objects.requireNonNull(target, "target");
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> TaskLookup
            .require(tasks, target.workspace(), target.task())
            .flatMap(task -> callers.seeing(granted, List.of(task))
                .map(caller -> visibleOrMissing(task, caller))))
        .flatMap(this::withItsData);
  }

  private Uni<Viewed> withItsData(HumanTask task) {
    return tasks.processData(task.workspace(), task.id())
        .map(data -> new Viewed(task, data));
  }

  private static HumanTask visibleOrMissing(HumanTask task, Caller caller) {
    if (!task.isVisibleTo(caller)) {
      throw TaskLookup.missing();
    }
    return task;
  }
}
