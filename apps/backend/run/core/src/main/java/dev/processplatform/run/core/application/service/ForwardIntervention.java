package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Leva ao motor o pedido de cancelar, pausar ou retomar que a API gravou
 * ({@code run.cancel-requested.v1}, {@code run.pause-requested.v1} e
 * {@code run.resume-requested.v1}), consumido pelo worker. Emite verdadeiro
 * quando o pedido foi entregue.
 *
 * <p>
 * NOTE: só entrega o pedido que a execução ainda espera; o que o motor já
 * cumpriu, ou que a execução encerrada deixou para trás, chega repetido e não
 * vai de novo. O resultado volta pelo workflow ({@link ApplyEngineResult});
 * o cancelamento de uma execução que o motor não conhece fecha a projeção aqui
 * ({@link Cancellations}).
 */
public final class ForwardIntervention {

  public record Command(WorkspaceId workspace, RunId run,
      Intervention.Kind kind, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final ExecutionEngine engine;
  private final Clock clock;

  public ForwardIntervention(Runs runs, ExecutionEngine engine, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Boolean> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> {
          if (!run.awaits(command.kind())) {
            return Uni.createFrom().item(false);
          }
          return delivered(run, command).replaceWith(true);
        });
  }

  private Uni<Void> delivered(ProcessRun run, Command command) {
    return switch (command.kind()) {
      case CANCEL -> Cancellations.forward(runs, engine, clock, run,
          command.context());
      case PAUSE -> engine.pause(run, command.context());
      case RESUME -> engine.resume(run, command.context());
      case MIGRATE -> Uni.createFrom().failure(new IllegalStateException(
          "o pedido de migração não é encaminhado por esta rota"));
    };
  }
}
