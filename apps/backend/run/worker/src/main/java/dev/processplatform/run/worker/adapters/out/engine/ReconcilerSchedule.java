package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;

import org.jboss.logging.Logger;

import dev.processplatform.run.worker.adapters.in.engine.ReconcilerWorkflow;
import dev.processplatform.run.worker.config.LifecycleOrder;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.client.schedules.ScheduleClient;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * A agenda de sistema do reconciliador (ADR 0029), registrada na partida como
 * toda {@link SystemSchedule}.
 */
@ApplicationScoped
public class ReconcilerSchedule {

  private static final Logger LOG = Logger.getLogger(ReconcilerSchedule.class);
  private static final Duration ROUND_TIMEOUT = Duration.ofMinutes(15);

  private final ReconcilerSettings reconciler;
  private final SystemSchedule schedule;

  public ReconcilerSchedule(ScheduleClient schedules,
      TemporalSettings temporal, ReconcilerSettings reconciler) {
    this.reconciler = reconciler;
    this.schedule = new SystemSchedule(schedules,
        new SystemSchedule.Round(ReconcilerWorkflow.SCHEDULE_ID,
            "do reconciliador", ReconcilerWorkflow.class,
            temporal.taskQueue(), reconciler.every(), ROUND_TIMEOUT));
  }

  void register(
      @Observes @Priority(LifecycleOrder.RECONCILER_START) StartupEvent event) {
    if (!reconciler.enabled()) {
      LOG.info("Agenda do reconciliador desligada (RUN_RECONCILER_ENABLED)");
      return;
    }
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
