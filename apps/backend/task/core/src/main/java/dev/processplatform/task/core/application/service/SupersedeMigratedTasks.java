package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Trata a migração de versão da execução ({@code run.migrated.v1}) do lado das
 * tarefas: supera as abertas ou bloqueadas da execução antiga, com a tarefa da
 * nova como sucessora, grava a antiga como predecessora da nova e copia para a
 * tarefa da nova, se ela já existir, os candidatos, a assunção e o prazo da
 * antiga.
 *
 * <p>
 * WHY: a antiga é superada antes de a nova apontar para ela, então a cópia lê
 * o estado final da antiga; a abertura da tarefa nova lê o predecessor e refaz
 * a leitura quando o registro muda no meio (ver {@link OpenTask}), e assim a
 * ordem de chegada das mensagens não muda o resultado.
 */
public final class SupersedeMigratedTasks {

  public record Command(WorkspaceId workspace, RunId from, RunId to,
      ActivationId activation, long runVersion, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(from, "from");
      Objects.requireNonNull(to, "to");
      Objects.requireNonNull(activation, "activation");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Tasks tasks;
  private final Clock clock;
  private final RunTasksUpdate update;

  public SupersedeMigratedTasks(Tasks tasks, Clock clock) {
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.update = new RunTasksUpdate(tasks, clock);
  }

  public Uni<Void> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return update.apply(command.workspace(), command.from(), command.context(),
        status -> status.migratedTo(command.to(), command.runVersion()),
        (task, by) -> task.supersededByMigration(
            TaskId.of(command.to(), task.activation()), by))
        .flatMap(superseded -> recordPredecessor(command))
        .flatMap(recorded -> inheritIntoSuccessor(command))
        .replaceWithVoid();
  }

  private Uni<RunStatus> recordPredecessor(Command command) {
    WriteSubject control = WriteSubject.ofRun(command.workspace(),
        command.to(), command.context());
    return TaskWrites.retrying(tasks, control, () -> tasks
        .runStatus(command.workspace(), command.to())
        .flatMap(current -> savedPredecessor(command, current)));
  }

  private Uni<RunStatus> savedPredecessor(Command command, RunStatus current) {
    Optional<RunStatus> next = current.migratedFrom(command.from());
    if (next.isEmpty()) {
      return Uni.createFrom().item(current);
    }
    return tasks.saveRunStatus(command.workspace(), next.get(),
        command.context());
  }

  private Uni<HumanTask> inheritIntoSuccessor(Command command) {
    TaskId successor = TaskId.of(command.to(), command.activation());
    TaskId predecessor = TaskId.of(command.from(), command.activation());
    WriteSubject inheritance = WriteSubject.ofTask(command.workspace(),
        successor, command.context());
    return TaskWrites.retrying(tasks, inheritance, () -> tasks
        .find(command.workspace(), successor)
        .flatMap(next -> inherited(command, next, predecessor)));
  }

  private Uni<HumanTask> inherited(Command command, HumanTask next,
      TaskId predecessor) {
    if (next == null) {
      return Uni.createFrom().nullItem();
    }
    return tasks.find(command.workspace(), predecessor)
        .flatMap(previous -> savedInheritance(command, next, previous));
  }

  private Uni<HumanTask> savedInheritance(Command command, HumanTask next,
      HumanTask previous) {
    if (previous == null) {
      return Uni.createFrom().nullItem();
    }
    CommandContext context = command.context();
    Authorship by = new Authorship(command.workspace(), context.actor(),
        context.key(), clock.instant());
    return TaskWrites.save(tasks, command.workspace(),
        next.inherit(previous, by), command.context());
  }
}
