package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.AdHocVerdict.Accepted;
import dev.processplatform.run.core.domain.model.AdHocVerdict.Rejected;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Entrega ao motor o pedido sobre uma tarefa avulsa que a API registrou
 * ({@code run.ad-hoc-activity-requested.v1} ou
 * {@code run.ad-hoc-activity-cancel-requested.v1}), consumido pelo worker, e
 * grava a recusa como {@code run.ad-hoc-activity-rejected.v1}.
 *
 * <p>
 * NOTE: o motor é a guarda final da tarefa que já não está aberta (ADR 0043);
 * a execução encerrada recusa com {@code run_closed} sem ir ao motor, porque
 * o encerramento não volta. O mesmo pedido entregue de novo depois do
 * encerramento não grava recusa quando a entrega já deixou um fato causado
 * por ela ({@link HandledDeliveries}).
 */
public final class DeliverAdHocActivity {

  public record Command(WorkspaceId workspace, RunId run, AdHocCommand asked,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(asked, "asked");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final RunTimeline timeline;
  private final ExecutionEngine engine;
  private final RejectAdHocActivity rejectAdHocActivity;

  public DeliverAdHocActivity(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.timeline = Objects.requireNonNull(timeline, "timeline");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.rejectAdHocActivity = new RejectAdHocActivity(runs,
        Objects.requireNonNull(clock, "clock"));
  }

  public Uni<AdHocVerdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> verdictOn(run, command));
  }

  private Uni<AdHocVerdict> verdictOn(ProcessRun run, Command command) {
    if (run.isClosed()) {
      return onClosedRun(command);
    }
    return engine.adHoc(run, command.asked(), command.context().key())
        .call(verdict -> recorded(verdict, command));
  }

  private Uni<AdHocVerdict> onClosedRun(Command command) {
    AdHocVerdict closed = new Rejected(Rejected.Reason.RUN_CLOSED);
    return HandledDeliveries
        .before(timeline, command.workspace(), command.run(),
            command.context().key())
        .call(handled -> Boolean.TRUE.equals(handled)
            ? Uni.createFrom().voidItem()
            : recorded(closed, command))
        .replaceWith(closed);
  }

  private Uni<?> recorded(AdHocVerdict verdict, Command command) {
    return switch (verdict) {
      case Accepted accepted -> Uni.createFrom().voidItem();
      case Rejected rejected -> rejectAdHocActivity
          .execute(new RejectAdHocActivity.Command(command.workspace(),
              command.run(), command.asked(), rejected, command.context()));
    };
  }
}
