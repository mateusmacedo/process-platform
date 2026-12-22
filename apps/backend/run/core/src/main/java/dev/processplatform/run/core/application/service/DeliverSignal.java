package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.SignalVerdict.Accepted;
import dev.processplatform.run.core.domain.model.SignalVerdict.Rejected;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Entrega ao motor o sinal que a API registrou
 * ({@code run.signal-requested.v1}), consumido pelo worker, e grava a recusa
 * como {@code run.signal-rejected.v1}.
 *
 * <p>
 * NOTE: o motor é a guarda final da ativação que já não espera o sinal
 * (ADR 0043); a execução encerrada recusa com {@code run_closed} sem ir ao
 * motor, porque o encerramento não volta. O identificador do sinal deduplica
 * a entrega no motor, e a chave do contexto, o {@code eventId} da mensagem,
 * é a causa do que o motor mudar e da recusa, assinada pelo sistema.
 *
 * <p>
 * NOTE: o mesmo sinal entregue de novo depois do encerramento não grava
 * recusa quando a entrega já deixou um fato causado por ela
 * ({@link HandledDeliveries}).
 */
public final class DeliverSignal {

  public record Command(WorkspaceId workspace, RunId run, Signal signal,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(signal, "signal");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final RunTimeline timeline;
  private final ExecutionEngine engine;
  private final RejectSignal rejectSignal;

  public DeliverSignal(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.timeline = Objects.requireNonNull(timeline, "timeline");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.rejectSignal = new RejectSignal(runs,
        Objects.requireNonNull(clock, "clock"));
  }

  public Uni<SignalVerdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> verdictOn(run, command));
  }

  private Uni<SignalVerdict> verdictOn(ProcessRun run, Command command) {
    if (run.isClosed()) {
      return onClosedRun(command);
    }
    return engine.signal(run, command.signal(), command.context().key())
        .call(verdict -> recorded(verdict, command));
  }

  private Uni<SignalVerdict> onClosedRun(Command command) {
    SignalVerdict closed = new Rejected(Rejected.Reason.RUN_CLOSED);
    return HandledDeliveries
        .before(timeline, command.workspace(), command.run(),
            command.context().key())
        .call(handled -> Boolean.TRUE.equals(handled)
            ? Uni.createFrom().voidItem()
            : recorded(closed, command))
        .replaceWith(closed);
  }

  private Uni<?> recorded(SignalVerdict verdict, Command command) {
    return switch (verdict) {
      case Accepted accepted -> Uni.createFrom().voidItem();
      case Rejected rejected -> rejectSignal
          .execute(new RejectSignal.Command(command.workspace(),
              command.run(), command.signal(), rejected, command.context()));
    };
  }
}
