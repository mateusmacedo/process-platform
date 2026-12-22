package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.DecisionVerdict.Rejected;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Grava que o motor recusou a decisão de uma tarefa
 * ({@code run.decision-rejected.v1}), para o {@code task} devolver ou superar
 * a tarefa.
 *
 * <p>
 * NOTE: a recusa chega por dois caminhos: na entrega da decisão, quando o
 * motor a recusa na hora, e pela atividade do workflow, quando a decisão
 * aceita encontra a etapa já resolvida por outra que veio antes dela. A chave
 * do contexto é o {@code eventId} da decisão, e o autor é o sistema.
 */
public final class RejectDecision {

  public record Command(WorkspaceId workspace, RunId run, TaskId task,
      Rejected rejection, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(rejection, "rejection");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public RejectDecision(Runs runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessRun> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.context();
    Authorship by = new Authorship(command.workspace(), Actor.system(),
        context.key(), clock.instant());
    return RunWrites.retrying(() -> RunLookup
        .require(runs, command.workspace(), command.run())
        .flatMap(run -> runs.save(command.workspace(),
            run.rejectDecision(command.task(), command.rejection(), by),
            context)));
  }
}
