package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;

import dev.processplatform.run.worker.adapters.in.engine.MigrationReconcileWorkflow;
import dev.processplatform.run.worker.config.LifecycleOrder;
import dev.processplatform.run.worker.config.MigrationSettings;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.client.schedules.ScheduleClient;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * A agenda de sistema do reconciliador de migrações (ADR 0029), registrada na
 * partida como toda {@link SystemSchedule}.
 */
@ApplicationScoped
public class MigrationReconcileSchedule {

  private static final Duration ROUND_TIMEOUT = Duration.ofMinutes(1);

  private final SystemSchedule schedule;

  public MigrationReconcileSchedule(ScheduleClient schedules,
      TemporalSettings temporal, MigrationSettings migration) {
    this.schedule = new SystemSchedule(schedules,
        new SystemSchedule.Round(MigrationReconcileWorkflow.SCHEDULE_ID,
            "do reconciliador de migrações", MigrationReconcileWorkflow.class,
            temporal.taskQueue(), migration.reconcileEvery(), ROUND_TIMEOUT));
  }

  void register(
      @Observes @Priority(LifecycleOrder.RECONCILER_START) StartupEvent event) {
    schedule.register();
  }

  void stop(
      @Observes @Priority(LifecycleOrder.RECONCILER_STOP) ShutdownEvent event) {
    schedule.stop();
  }

  /** Cria a agenda ou, se ela já existe, a deixa igual à de agora. */
  String upsert(String scheduleId) {
    return schedule.upsert(scheduleId);
  }
}
