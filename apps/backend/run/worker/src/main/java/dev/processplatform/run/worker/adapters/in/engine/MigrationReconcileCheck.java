package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;

import org.jboss.logging.Logger;

import dev.processplatform.run.core.application.service.ReconcileMigrations;
import jakarta.inject.Singleton;

/**
 * A atividade que roda o reconciliador de migrações no núcleo e devolve a
 * contagem da rodada.
 *
 * <p>
 * NOTE: {@code Singleton}, e não um bean de escopo normal, para o Temporal
 * ler a interface de atividade na própria classe.
 */
@Singleton
public class MigrationReconcileCheck implements MigrationReconcileActivities {

  private static final Logger LOG = Logger
      .getLogger(MigrationReconcileCheck.class);
  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(25);

  private final ReconcileMigrations reconcile;

  public MigrationReconcileCheck(ReconcileMigrations reconcile) {
    this.reconcile = reconcile;
  }

  @Override
  public MigrationRound reconcileOpen() {
    return ScheduledRound.traced(MigrationReconcileWorkflow.SCHEDULE_ID,
        this::reconciled);
  }

  private MigrationRound reconciled() {
    ReconcileMigrations.Report report = reconcile.execute()
        .await().atMost(CALL_TIMEOUT);
    if (report.failed() > 0) {
      LOG.warnf("Reconciliação de migrações: %d registro(s) falharam de %d"
          + " conferido(s), %d avançado(s)", report.failed(), report.checked(),
          report.advanced());
    }
    return new MigrationRound(report.checked(), report.advanced(),
        report.failed());
  }
}
