package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.DecisionVerdict.Accepted;
import dev.processplatform.run.core.domain.model.DecisionVerdict.Rejected;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Entrega ao motor a decisão de uma tarefa ({@code task.decided.v1}),
 * consumida pelo worker, e grava a recusa como
 * {@code run.decision-rejected.v1}, para o {@code task} devolver ou superar a
 * tarefa.
 *
 * <p>
 * NOTE: o motor é a guarda final da pausa e da etapa já resolvida (ADR 0040);
 * a execução encerrada recusa com {@code run_closed} sem ir ao motor, porque o
 * encerramento não volta. A chave do contexto é o {@code eventId} da decisão,
 * que o motor usa para deduplicar a entrega e que vira a causa da recusa,
 * assinada pelo sistema.
 *
 * <p>
 * NOTE: a mesma decisão entregue de novo depois do encerramento não grava
 * recusa: a entrega que já deixou um fato causado por ela na linha do tempo
 * (a etapa decidida, quando o motor a aplicou, ou a recusa já gravada) não
 * deixa outro ({@link HandledDeliveries}).
 */
public final class DeliverDecision {

  public record Command(WorkspaceId workspace, RunId run, Decision decision,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(decision, "decision");
      Objects.requireNonNull(context, "context");
    }
  }

  private static final String MIGRATION_IN_PROGRESS = "A execução está sendo migrada.";

  private final Runs runs;
  private final RunTimeline timeline;
  private final ExecutionEngine engine;
  private final RejectDecision rejectDecision;

  public DeliverDecision(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.timeline = Objects.requireNonNull(timeline, "timeline");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.rejectDecision = new RejectDecision(runs,
        Objects.requireNonNull(clock, "clock"));
  }

  public Uni<DecisionVerdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> verdictOn(run, command));
  }

  private Uni<DecisionVerdict> verdictOn(ProcessRun run, Command command) {
    if (run.isClosed()) {
      return onClosedRun(command);
    }
    if (run.awaits(Intervention.Kind.MIGRATE)) {
      return Uni.createFrom().failure(
          RunError.migrationInProgress(MIGRATION_IN_PROGRESS));
    }
    return engine.deliver(run, command.decision(), command.context().key())
        .call(verdict -> recorded(verdict, command));
  }

  private Uni<DecisionVerdict> onClosedRun(Command command) {
    DecisionVerdict closed = new Rejected(Rejected.Reason.RUN_CLOSED);
    return HandledDeliveries
        .before(timeline, command.workspace(), command.run(),
            command.context().key())
        .call(handled -> Boolean.TRUE.equals(handled)
            ? Uni.createFrom().voidItem()
            : recorded(closed, command))
        .replaceWith(closed);
  }

  private Uni<?> recorded(DecisionVerdict verdict, Command command) {
    return switch (verdict) {
      case Accepted accepted -> Uni.createFrom().voidItem();
      case Rejected rejected -> rejectDecision
          .execute(new RejectDecision.Command(command.workspace(),
              command.run(), command.decision().task(), rejected,
              command.context()));
    };
  }
}
