package dev.processplatform.run.worker.adapters.in.engine;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * As atividades dos workflows que o relógio chama, e não uma execução: as
 * rodadas dos reconciliadores, a do vencimento das mensagens guardadas e os
 * Inícios por tempo.
 */
@ApplicationScoped
public class ScheduledActivities {

  private final ReconcilerActivities reconciler;
  private final MigrationReconcileActivities migrationReconcile;
  private final MessageExpiryActivities messageExpiry;
  private final TimerStartActivities timerStarts;

  public ScheduledActivities(ReconcilerActivities reconciler,
      MigrationReconcileActivities migrationReconcile,
      MessageExpiryActivities messageExpiry,
      TimerStartActivities timerStarts) {
    this.reconciler = reconciler;
    this.migrationReconcile = migrationReconcile;
    this.messageExpiry = messageExpiry;
    this.timerStarts = timerStarts;
  }

  /** As implementações, na forma em que o worker do Temporal as registra. */
  Object[] implementations() {
    return new Object[]{reconciler, migrationReconcile, messageExpiry,
        timerStarts};
  }
}
