package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Aplica na execução o que o motor fez: pausou ({@code run.paused.v1}),
 * retomou ({@code run.resumed.v1}) ou encerrou ({@code run.closed.v1}).
 *
 * <p>
 * NOTE: chamado pela atividade do workflow depois da pausa, da retomada ou do
 * fim, e pelo reconciliador com o que o motor descreve. O estado que a
 * execução já tem não grava nada.
 */
public final class ApplyEngineResult {

  public record Command(WorkspaceId workspace, RunId run, EngineState state,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(state, "state");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final Clock clock;

  public ApplyEngineResult(Runs runs, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessRun> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.context();
    return RunWrites.retrying(() -> RunLookup
        .require(runs, command.workspace(), command.run())
        .flatMap(run -> {
          Authorship by = new Authorship(command.workspace(), context.actor(),
              context.key(), clock.instant());
          return RunWrites.save(runs, command.workspace(),
              run.reconcile(command.state(), by), context);
        }));
  }
}
