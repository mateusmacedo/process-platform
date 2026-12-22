package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.jboss.logging.Logger;

import dev.processplatform.run.worker.adapters.in.engine.MigrationReconcileWorkflow;
import dev.processplatform.run.worker.config.LifecycleOrder;
import dev.processplatform.run.worker.config.MigrationSettings;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.smallrye.mutiny.subscription.Cancellable;
import io.temporal.api.enums.v1.ScheduleOverlapPolicy;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.schedules.Schedule;
import io.temporal.client.schedules.ScheduleActionStartWorkflow;
import io.temporal.client.schedules.ScheduleAlreadyRunningException;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleIntervalSpec;
import io.temporal.client.schedules.ScheduleOptions;
import io.temporal.client.schedules.SchedulePolicy;
import io.temporal.client.schedules.ScheduleSpec;
import io.temporal.client.schedules.ScheduleUpdate;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * A agenda de sistema do reconciliador (ADR 0029): sem workspace, dispara
 * uma rodada a cada intervalo, uma por vez ({@code SKIP}). O worker a cria na
 * partida, ou a atualiza se ela já existe, para a agenda mudar junto do
 * código do workflow que ela dispara.
 *
 * <p>
 * NOTE: o registro roda em segundo plano e tenta de novo até o Temporal
 * responder, com a espera crescendo até 1 min, para o worker subir com o
 * servidor fora do ar, como a conexão preguiçosa; a parada o cancela.
 */
@ApplicationScoped
public class MigrationReconcileSchedule {

  private static final Logger LOG = Logger
      .getLogger(MigrationReconcileSchedule.class);
  // WHY: uma rodada travada não segura a agenda para sempre (a seguinte só
  // começa quando ela termina), e a atividade desiste bem antes disso.
  private static final Duration ROUND_TIMEOUT = Duration.ofMinutes(1);
  private static final Duration CATCHUP_WINDOW = Duration.ofMinutes(1);
  private static final Duration FIRST_RETRY = Duration.ofSeconds(1);
  private static final Duration LONGEST_RETRY = Duration.ofMinutes(1);

  private final ScheduleClient schedules;
  private final TemporalSettings temporal;
  private final MigrationSettings migration;
  private final AtomicInteger attempts = new AtomicInteger();
  private Cancellable registering;

  public MigrationReconcileSchedule(ScheduleClient schedules,
      TemporalSettings temporal, MigrationSettings migration) {
    this.schedules = schedules;
    this.temporal = temporal;
    this.migration = migration;
  }

  void register(
      @Observes @Priority(LifecycleOrder.RECONCILER_START) StartupEvent event) {
    registering = Uni.createFrom()
        .item(() -> upsert(MigrationReconcileWorkflow.SCHEDULE_ID))
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .onFailure().invoke(this::firstFailure).onFailure().retry()
        .withBackOff(FIRST_RETRY, LONGEST_RETRY).indefinitely().subscribe()
        .with(this::registered);
  }

  void stop(
      @Observes @Priority(LifecycleOrder.RECONCILER_STOP) ShutdownEvent event) {
    if (registering != null) {
      registering.cancel();
    }
  }

  /** Cria a agenda ou, se ela já existe, a deixa igual à de agora. */
  String upsert(String scheduleId) {
    attempts.incrementAndGet();
    Schedule schedule = scheduleOf();
    try {
      schedules.createSchedule(scheduleId, schedule,
          ScheduleOptions.newBuilder().build());
      return "criada";
    } catch (ScheduleAlreadyRunningException exists) {
      schedules.getHandle(scheduleId)
          .update(input -> new ScheduleUpdate(schedule));
      return "atualizada";
    }
  }

  private Schedule scheduleOf() {
    WorkflowOptions round = WorkflowOptions.newBuilder()
        .setWorkflowId(MigrationReconcileWorkflow.SCHEDULE_ID)
        .setTaskQueue(temporal.taskQueue())
        .setWorkflowRunTimeout(ROUND_TIMEOUT).build();
    return Schedule.newBuilder()
        .setAction(ScheduleActionStartWorkflow.newBuilder()
            .setWorkflowType(MigrationReconcileWorkflow.class).setOptions(round)
            .build())
        .setSpec(ScheduleSpec.newBuilder()
            .setIntervals(
                List.of(new ScheduleIntervalSpec(migration.reconcileEvery())))
            .build())
        .setPolicy(SchedulePolicy.newBuilder()
            .setOverlap(ScheduleOverlapPolicy.SCHEDULE_OVERLAP_POLICY_SKIP)
            .setCatchupWindow(CATCHUP_WINDOW).build())
        .build();
  }

  private void firstFailure(Throwable failure) {
    if (attempts.get() == 1) {
      LOG.warnf("Agenda do reconciliador não registrada; tentando de novo"
          + " até o Temporal responder: %s", failure.getMessage());
    }
  }

  private void registered(String outcome) {
    LOG.infof("Agenda %s do reconciliador %s: a cada %d s, uma rodada por vez"
        + " (tentativas=%d)", MigrationReconcileWorkflow.SCHEDULE_ID, outcome,
        migration.reconcileEvery().toSeconds(), attempts.get());
  }
}
