package dev.processplatform.task.core.application.service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Diz por quais das tarefas dadas quem pede responde agora, pela mesma regra
 * que assume e decide a tarefa. Quem usa a API mostra a resposta e não repete
 * a regra.
 *
 * <p>
 * NOTE: não confere permissão, porque as tarefas vêm de um caso de uso que já
 * conferiu a dele, e a resposta é só sobre a própria pessoa. Responder pela
 * tarefa não diz que ela está livre nem que a pessoa tem
 * {@code tasks:complete}.
 */
public final class FindEligibleTasks {

  public record Command(WorkspaceId workspace, List<HumanTask> tasks) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      tasks = List.copyOf(tasks);
    }
  }

  private final Grants grants;
  private final Callers callers;

  public FindEligibleTasks(Grants grants, People people) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
  }

  public Uni<Set<TaskId>> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .flatMap(granted -> callers.answeringFor(granted, command.tasks()))
        .map(caller -> eligibleOf(command.tasks(), caller));
  }

  private static Set<TaskId> eligibleOf(List<HumanTask> tasks, Caller caller) {
    Set<TaskId> eligible = new HashSet<>();
    for (HumanTask task : tasks) {
      if (task.isEligible(caller)) {
        eligible.add(task.id());
      }
    }
    return Set.copyOf(eligible);
  }
}
