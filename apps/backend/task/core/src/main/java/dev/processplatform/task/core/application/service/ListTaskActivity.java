package dev.processplatform.task.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.TaskActivities;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lista o histórico da tarefa com {@code tasks:read}, do registro mais
 * recente ao mais antigo, de {@value #PAGE_SIZE} em {@value #PAGE_SIZE}. A
 * tarefa é lida antes, como na leitura dela: a de outro workspace, a que não
 * existe e a que quem pede não vê respondem {@code not_found}.
 */
public final class ListTaskActivity {

  static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(TaskTarget target, String cursor) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final TaskActivities activities;

  public ListTaskActivity(Grants grants, People people, Tasks tasks,
      TaskActivities activities) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.activities = Objects.requireNonNull(activities, "activities");
  }

  public Uni<TaskActivities.Results> execute(Command command) {
    TaskTarget target = command.target();
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> TaskLookup
            .require(tasks, target.workspace(), target.task())
            .flatMap(task -> callers.seeing(granted, List.of(task))
                .invoke(caller -> requireVisible(task, caller))))
        .flatMap(visible -> activities.list(target.workspace(),
            new TaskActivities.Listing(target.task(), command.cursor(),
                PAGE_SIZE)));
  }

  private static void requireVisible(HumanTask task, Caller caller) {
    if (!task.isVisibleTo(caller)) {
      throw TaskLookup.missing();
    }
  }
}
