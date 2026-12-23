package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Decide a tarefa pela API: confere a permissão {@code tasks:complete}, aplica
 * a decisão com a pessoa como autora e grava, com o {@code task.decided.v1}
 * que leva a decisão ao workflow; decidir assume a tarefa. Recusa com
 * {@code task_expired} a tarefa vencida ou com o prazo passado, com
 * {@code task_superseded} a superada, com {@code task_closed} a decidida ou
 * fechada (inclusive a que outra pessoa decidiu ao mesmo tempo), com
 * {@code not_assignee} quem não responde pela tarefa ou não a assumiu quando
 * outra pessoa assumiu, com {@code run_paused} a bloqueada e com
 * {@code invalid_input} a decisão que a etapa não aceita.
 */
public final class DecideTask {

  public static final TaskPermission REQUIRED = TaskPermission.COMPLETE;

  public record Command(TaskTarget target, TaskDecision decision,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(decision, "decision");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final Clock clock;
  private final ExpressionEngine expressions;

  public DecideTask(Grants grants, People people, Tasks tasks, Clock clock,
      ExpressionEngine expressions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
  }

  public Uni<HumanTask> execute(Command command) {
    Objects.requireNonNull(command, "command");
    TaskTarget target = command.target();
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      CommandContext context = command.request()
          .by(Actor.of(granted.person()));
      return TaskWrites.retrying(() -> TaskLookup
          .require(tasks, target.workspace(), target.task())
          .flatMap(task -> callers.actingOn(granted, task)
              .flatMap(caller -> tasks.save(target.workspace(),
                  task.decide(command.decision(), caller,
                      authorship(target, context), expressions),
                  context))));
    });
  }

  private Authorship authorship(TaskTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
