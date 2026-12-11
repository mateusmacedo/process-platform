package dev.playground.run.core.application.service;

import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.Decision;
import dev.playground.run.core.domain.model.DecisionVerdict;
import dev.playground.run.core.domain.model.DecisionVerdict.Accepted;
import dev.playground.run.core.domain.model.DecisionVerdict.Rejected;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.TimelineEntry;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.ExecutionEngine;
import dev.playground.run.core.domain.port.out.RunTimeline;
import dev.playground.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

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
 * deixa outro. A linha do tempo, e não o recibo, que vence em 24 horas,
 * vale também para a entrega que volta da fila de falhas dias depois.
 */
public final class DeliverDecision {

  /** Fatos lidos por página na busca da entrega já aplicada. */
  static final int TIMELINE_PAGE = 100;

  public record Command(WorkspaceId workspace, RunId run, Decision decision,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(decision, "decision");
      Objects.requireNonNull(context, "context");
    }
  }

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
    return engine.deliver(run, command.decision(), command.context().key())
        .call(verdict -> recorded(verdict, command));
  }

  private Uni<DecisionVerdict> onClosedRun(Command command) {
    DecisionVerdict closed = new Rejected(Rejected.Reason.RUN_CLOSED);
    return handledBefore(command, null)
        .call(handled -> Boolean.TRUE.equals(handled)
            ? Uni.createFrom().voidItem()
            : recorded(closed, command))
        .replaceWith(closed);
  }

  /** A entrega já deixou um fato causado por ela, de qualquer página. */
  private Uni<Boolean> handledBefore(Command command, String cursor) {
    RunTimeline.Listing page = new RunTimeline.Listing(command.run(), cursor,
        TIMELINE_PAGE);
    String delivery = command.context().key().value();
    return timeline.list(command.workspace(), page).flatMap(results -> {
      if (causedBy(results.entries(), delivery)) {
        return Uni.createFrom().item(true);
      }
      if (results.nextCursor() == null) {
        return Uni.createFrom().item(false);
      }
      return handledBefore(command, results.nextCursor());
    });
  }

  private static boolean causedBy(List<TimelineEntry> entries,
      String delivery) {
    for (TimelineEntry entry : entries) {
      if (entry.causationId().equals(delivery)) {
        return true;
      }
    }
    return false;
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
