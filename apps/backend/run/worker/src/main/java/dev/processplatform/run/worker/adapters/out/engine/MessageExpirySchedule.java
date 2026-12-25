package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;

import org.jboss.logging.Logger;

import dev.processplatform.run.worker.adapters.in.engine.MessageExpiryWorkflow;
import dev.processplatform.run.worker.config.LifecycleOrder;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.client.schedules.ScheduleClient;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * A agenda de sistema do vencimento das mensagens guardadas (ADR 0057),
 * registrada na partida como toda {@link SystemSchedule}.
 */
@ApplicationScoped
public class MessageExpirySchedule {

  private static final Logger LOG = Logger
      .getLogger(MessageExpirySchedule.class);
  private static final Duration ROUND_TIMEOUT = Duration.ofMinutes(2);

  private final MessageExpirySettings expiry;
  private final SystemSchedule schedule;

  public MessageExpirySchedule(ScheduleClient schedules,
      TemporalSettings temporal, MessageExpirySettings expiry) {
    this.expiry = expiry;
    this.schedule = new SystemSchedule(schedules,
        new SystemSchedule.Round(MessageExpiryWorkflow.SCHEDULE_ID,
            "do vencimento das mensagens guardadas",
            MessageExpiryWorkflow.class, temporal.taskQueue(), expiry.every(),
            ROUND_TIMEOUT));
  }

  void register(
      @Observes @Priority(LifecycleOrder.RECONCILER_START) StartupEvent event) {
    if (!expiry.enabled()) {
      LOG.info("Agenda do vencimento das mensagens guardadas desligada"
          + " (RUN_MESSAGE_EXPIRY_ENABLED)");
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
