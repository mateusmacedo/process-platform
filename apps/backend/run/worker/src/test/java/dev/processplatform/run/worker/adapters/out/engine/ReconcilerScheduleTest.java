package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.worker.adapters.in.engine.ReconcilerWorkflow;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.api.enums.v1.ScheduleOverlapPolicy;
import io.temporal.client.schedules.Schedule;
import io.temporal.client.schedules.ScheduleActionStartWorkflow;
import io.temporal.client.schedules.ScheduleAlreadyRunningException;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleHandle;
import io.temporal.client.schedules.ScheduleOptions;
import io.temporal.client.schedules.ScheduleUpdate;
import io.temporal.client.schedules.ScheduleUpdateInput;
import io.temporal.workflow.Functions;

/**
 * O registro da agenda do reconciliador: cria, atualiza a que existe, tenta
 * de novo até o Temporal responder e fica parado quando desligado.
 */
class ReconcilerScheduleTest {

  private final ScheduleClient schedules = mock(ScheduleClient.class);

  private static TemporalSettings temporal() {
    TemporalSettings settings = mock(TemporalSettings.class);
    when(settings.taskQueue()).thenReturn("run-worker");
    return settings;
  }

  private static ReconcilerSettings reconciler(boolean enabled) {
    ReconcilerSettings settings = mock(ReconcilerSettings.class);
    when(settings.enabled()).thenReturn(enabled);
    when(settings.every()).thenReturn(Duration.ofMinutes(5));
    return settings;
  }

  private ReconcilerSchedule schedule(boolean enabled) {
    return new ReconcilerSchedule(schedules, temporal(), reconciler(enabled));
  }

  @Test
  void createsTheScheduleOfTheReconcilerOneRoundAtATime() {
    ArgumentCaptor<Schedule> created = ArgumentCaptor.forClass(Schedule.class);

    assertEquals("criada",
        schedule(true).upsert(ReconcilerWorkflow.SCHEDULE_ID));

    verify(schedules).createSchedule(eq(ReconcilerWorkflow.SCHEDULE_ID),
        created.capture(), any(ScheduleOptions.class));
    Schedule sent = created.getValue();
    assertEquals(ScheduleOverlapPolicy.SCHEDULE_OVERLAP_POLICY_SKIP,
        sent.getPolicy().getOverlap());
    assertEquals(Duration.ofMinutes(5),
        sent.getSpec().getIntervals().get(0).getEvery());
    ScheduleActionStartWorkflow action = (ScheduleActionStartWorkflow) sent
        .getAction();
    assertEquals("ReconcilerWorkflow", action.getWorkflowType());
    assertEquals("run-worker", action.getOptions().getTaskQueue());
  }

  @Test
  @SuppressWarnings("unchecked")
  void updatesTheScheduleThatAlreadyExists() {
    ScheduleHandle handle = mock(ScheduleHandle.class);
    when(schedules.createSchedule(anyString(), any(Schedule.class),
        any(ScheduleOptions.class))).thenThrow(
            new ScheduleAlreadyRunningException(new RuntimeException("já")));
    when(schedules.getHandle(ReconcilerWorkflow.SCHEDULE_ID))
        .thenReturn(handle);
    ArgumentCaptor<Functions.Func1<ScheduleUpdateInput, ScheduleUpdate>> update = ArgumentCaptor
        .forClass(Functions.Func1.class);

    assertEquals("atualizada",
        schedule(true).upsert(ReconcilerWorkflow.SCHEDULE_ID));

    verify(handle).update(update.capture());
    assertEquals(ScheduleOverlapPolicy.SCHEDULE_OVERLAP_POLICY_SKIP, update
        .getValue().apply(null).getSchedule().getPolicy().getOverlap());
  }

  @Test
  void registersInTheBackgroundUntilTheTemporalAnswers() {
    ScheduleHandle created = mock(ScheduleHandle.class);
    when(schedules.createSchedule(anyString(), any(Schedule.class),
        any(ScheduleOptions.class)))
        .thenThrow(new IllegalStateException("fora do ar"))
        .thenReturn(created);
    ReconcilerSchedule schedule = schedule(true);

    schedule.register(new StartupEvent());

    verify(schedules, timeout(10_000).times(2)).createSchedule(anyString(),
        any(Schedule.class), any(ScheduleOptions.class));
    schedule.stop(new ShutdownEvent());
  }

  @Test
  void leavesTheScheduleAloneWhenTheReconcilerIsOff() {
    ReconcilerSchedule schedule = schedule(false);

    schedule.register(new StartupEvent());
    schedule.stop(new ShutdownEvent());

    verifyNoInteractions(schedules);
  }
}
