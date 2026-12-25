package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.stream.Stream;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.ReconcileRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.out.engine.ClosedRuns;
import dev.processplatform.run.worker.adapters.out.engine.ClosedRuns.ClosedRun;
import jakarta.inject.Singleton;

/**
 * A atividade do reconciliador: lê na visibilidade do motor as execuções
 * encerradas na janela e entrega cada uma ao {@code ReconcileRun} do
 * {@code run-core}, com o workspace que ela leva.
 *
 * <p>
 * NOTE: {@code Singleton}, e não um bean de escopo normal, para o Temporal
 * ler a interface de atividade na própria classe, como as atividades do
 * interpretador.
 */
@Singleton
public class ClosedRunsCheck implements ReconcilerActivities {

  private static final Logger LOG = Logger.getLogger(ClosedRunsCheck.class);
  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(30);

  private final ClosedRuns closedRuns;
  private final ReconcileRun reconcileRun;

  public ClosedRunsCheck(ClosedRuns closedRuns, ReconcileRun reconcileRun) {
    this.closedRuns = closedRuns;
    this.reconcileRun = reconcileRun;
  }

  @Override
  public ReconcileReport reconcileClosed(ReconcileWindow window) {
    return ScheduledRound.traced(ReconcilerWorkflow.SCHEDULE_ID,
        () -> reconciled(window));
  }

  private ReconcileReport reconciled(ReconcileWindow window) {
    int checked = 0;
    int corrected = 0;
    try (Stream<ClosedRun> closed = closedRuns.between(
        Instant.parse(window.since()), Instant.parse(window.until()))) {
      Iterator<ClosedRun> runs = closed.iterator();
      while (runs.hasNext()) {
        ClosedRun run = runs.next();
        checked++;
        if (corrected(run, window)) {
          corrected++;
        }
      }
    }
    ReconcileReport report = new ReconcileReport(checked, corrected);
    LogContext.adding(Map.of(LogContext.OPERATION_ID, window.correlationId()),
        () -> LOG.infof("Reconciliação conferiu %d execução(ões) encerrada(s)"
            + " no motor e corrigiu %d projeção(ões) janela=%s..%s rodada=%s",
            report.checked(), report.corrected(), window.since(),
            window.until(), window.correlationId()));
    return report;
  }

  private boolean corrected(ClosedRun run, ReconcileWindow window) {
    if (run.workspaceId() == null) {
      LogContext.adding(keysOf(run, window),
          () -> LOG.warnf("Execução encerrada no motor sem workspace; a"
              + " projeção não é tocada run=%s status=%s", run.runId(),
              run.status()));
      return false;
    }
    boolean fixed = reconcileRun
        .execute(new ReconcileRun.Command(new WorkspaceId(run.workspaceId()),
            new RunId(run.runId()), window.correlationId()))
        .await().atMost(CALL_TIMEOUT);
    if (fixed) {
      LogContext.adding(keysOf(run, window),
          () -> LOG.warnf("Projeção aberta de execução encerrada no motor"
              + " corrigida run=%s workspace=%s status=%s", run.runId(),
              run.workspaceId(), run.status()));
    }
    return fixed;
  }

  /** A execução da linha e a rodada, que é a operação da correção. */
  private static Map<String, String> keysOf(ClosedRun run,
      ReconcileWindow window) {
    Map<String, String> keys = new HashMap<>();
    keys.put(LogContext.WORKSPACE_ID, run.workspaceId());
    keys.put(LogContext.RUN_ID, run.runId());
    keys.put(LogContext.OPERATION_ID, window.correlationId());
    return keys;
  }
}
