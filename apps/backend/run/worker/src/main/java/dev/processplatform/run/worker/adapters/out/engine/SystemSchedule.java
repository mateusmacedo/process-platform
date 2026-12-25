package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.jboss.logging.Logger;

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

/**
 * Uma agenda de sistema do worker no Temporal (ADR 0029): sem workspace,
 * dispara uma rodada a cada intervalo, uma por vez ({@code SKIP}). O worker a
 * cria na partida, ou a atualiza se ela já existe, para a agenda mudar junto do
 * código do workflow que ela dispara.
 *
 * <p>
 * NOTE: o registro roda em segundo plano e tenta de novo até o Temporal
 * responder, com a espera crescendo até 1 min, para o worker subir com o
 * servidor fora do ar, como a conexão preguiçosa; a parada o cancela.
 */
final class SystemSchedule {

  private static final Logger LOG = Logger.getLogger(SystemSchedule.class);
  private static final Duration CATCHUP_WINDOW = Duration.ofMinutes(1);
  private static final Duration FIRST_RETRY = Duration.ofSeconds(1);
  private static final Duration LONGEST_RETRY = Duration.ofMinutes(1);

  /**
   * O que a agenda dispara: o id, que é também o do workflow, para que ela
   * serve, na linha de log, o workflow, a fila, o intervalo e o prazo de uma
   * rodada.
   *
   * <p>
   * WHY: com o prazo, uma rodada travada não segura a agenda para sempre (a
   * seguinte só começa quando ela termina); a atividade desiste bem antes.
   */
  record Round(String id, String purpose, Class<?> workflow, String taskQueue,
      Duration every, Duration timeout) {
  }

  private final ScheduleClient schedules;
  private final Round round;
  private final AtomicInteger attempts = new AtomicInteger();
  private Cancellable registering;

  SystemSchedule(ScheduleClient schedules, Round round) {
    this.schedules = schedules;
    this.round = round;
  }

  void register() {
    registering = Uni.createFrom().item(() -> upsert(round.id()))
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .onFailure().invoke(this::firstFailure).onFailure().retry()
        .withBackOff(FIRST_RETRY, LONGEST_RETRY).indefinitely().subscribe()
        .with(this::registered);
  }

  void stop() {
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
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setWorkflowId(round.id()).setTaskQueue(round.taskQueue())
        .setWorkflowRunTimeout(round.timeout()).build();
    return Schedule.newBuilder()
        .setAction(ScheduleActionStartWorkflow.newBuilder()
            .setWorkflowType(round.workflow()).setOptions(options).build())
        .setSpec(ScheduleSpec.newBuilder()
            .setIntervals(List.of(new ScheduleIntervalSpec(round.every())))
            .build())
        .setPolicy(SchedulePolicy.newBuilder()
            .setOverlap(ScheduleOverlapPolicy.SCHEDULE_OVERLAP_POLICY_SKIP)
            .setCatchupWindow(CATCHUP_WINDOW).build())
        .build();
  }

  private void firstFailure(Throwable failure) {
    if (attempts.get() == 1) {
      LOG.warnf("Agenda %s não registrada; tentando de novo até o Temporal"
          + " responder: %s", round.purpose(), failure.getMessage());
    }
  }

  private void registered(String outcome) {
    LOG.infof("Agenda %s %s %s: a cada %d s, uma rodada por vez"
        + " (tentativas=%d)", round.id(), round.purpose(), outcome,
        round.every().toSeconds(), attempts.get());
  }
}
