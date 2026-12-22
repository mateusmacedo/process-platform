package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.ResolutionVerdict.Accepted;
import dev.processplatform.run.core.domain.model.ResolutionVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Entrega ao motor a resolução de incidente que a API registrou
 * ({@code run.incident-resolution-requested.v1}), consumida pelo worker, e
 * grava a recusa como {@code run.incident-resolution-rejected.v1}.
 *
 * <p>
 * NOTE: a chave do contexto, o {@code eventId} da mensagem, é o identificador
 * da entrega, que o motor deduplica, e a causa do que ele mudar e da recusa.
 * A execução encerrada recusa com {@code run_closed} sem ir ao motor, a não
 * ser que a entrega já tenha deixado um fato causado por ela
 * ({@link HandledDeliveries}).
 */
public final class DeliverResolution {

  public record Command(WorkspaceId workspace, RunId run,
      Resolution resolution, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(resolution, "resolution");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final RunTimeline timeline;
  private final ExecutionEngine engine;
  private final RejectResolution rejectResolution;

  public DeliverResolution(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.timeline = Objects.requireNonNull(timeline, "timeline");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.rejectResolution = new RejectResolution(runs,
        Objects.requireNonNull(clock, "clock"));
  }

  public Uni<ResolutionVerdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> verdictOn(run, command));
  }

  private Uni<ResolutionVerdict> verdictOn(ProcessRun run, Command command) {
    if (run.isClosed()) {
      return onClosedRun(command);
    }
    return engine
        .resolve(run, command.resolution(), command.context().key())
        .call(verdict -> recorded(verdict, command));
  }

  private Uni<ResolutionVerdict> onClosedRun(Command command) {
    ResolutionVerdict closed = new Rejected(Rejected.Reason.RUN_CLOSED,
        Optional.empty());
    return HandledDeliveries
        .before(timeline, command.workspace(), command.run(),
            command.context().key())
        .call(handled -> Boolean.TRUE.equals(handled)
            ? Uni.createFrom().voidItem()
            : recorded(closed, command))
        .replaceWith(closed);
  }

  private Uni<?> recorded(ResolutionVerdict verdict, Command command) {
    return switch (verdict) {
      case Accepted accepted -> Uni.createFrom().voidItem();
      case Rejected rejected -> rejectResolution
          .execute(new RejectResolution.Command(command.workspace(),
              command.run(), command.resolution().incident(), rejected,
              command.context()));
    };
  }
}
