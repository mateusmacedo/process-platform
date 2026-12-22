package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Confere a execução que o motor diz ter encerrado e, se a projeção ainda a
 * tem aberta, encerra a projeção como o motor descreve, com o
 * {@code run.closed.v1} (ADR 0029 e ADR 0040). Emite verdadeiro quando
 * corrigiu a projeção.
 *
 * <p>
 * NOTE: o reconciliador acha a execução pela visibilidade do motor, com o
 * workspace que ela leva; a projeção é lida nesse workspace, e a que não
 * existe nele não é tocada. Só o encerramento é corrigido: a pausa e a
 * retomada o workflow projeta sozinho. A chave é
 * {@code <runId>/reconciled}, para a correção repetida não gravar de novo.
 */
public final class ReconcileRun {

  static final String KEY_SUFFIX = "/reconciled";

  public record Command(WorkspaceId workspace, RunId run,
      String correlationId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(correlationId, "correlationId");
    }
  }

  private final Runs runs;
  private final ExecutionEngine engine;
  private final Clock clock;

  public ReconcileRun(Runs runs, ExecutionEngine engine, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Boolean> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return runs.find(command.workspace(), command.run())
        .flatMap(run -> {
          if (run == null || run.isClosed()) {
            return Uni.createFrom().item(false);
          }
          return engine.describe(run).flatMap(state -> corrected(command,
              state));
        });
  }

  private Uni<Boolean> corrected(Command command, EngineState state) {
    if (!(state instanceof EngineState.Closed closed)) {
      return Uni.createFrom().item(false);
    }
    CommandContext context = new CommandContext(Actor.system(),
        new IdempotencyKey(command.run().value() + KEY_SUFFIX),
        "reconciled:" + closed.cause().value(), command.correlationId());
    return RunWrites.retrying(() -> RunLookup
        .require(runs, command.workspace(), command.run())
        .flatMap(run -> written(command, context,
            run.reconcile(closed, authorship(command, context)))));
  }

  private Uni<Boolean> written(Command command, CommandContext context,
      Change<ProcessRun> change) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(false);
    }
    return runs.save(command.workspace(), change, context).replaceWith(true);
  }

  private Authorship authorship(Command command, CommandContext context) {
    return new Authorship(command.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
