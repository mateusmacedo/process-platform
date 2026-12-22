package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.worker.adapters.in.engine.MigrationReconcileWorkflow;
import dev.processplatform.run.worker.config.MigrationSettings;
import io.temporal.api.enums.v1.ScheduleOverlapPolicy;
import io.temporal.client.schedules.Schedule;
import io.temporal.client.schedules.ScheduleActionStartWorkflow;
import io.temporal.client.schedules.ScheduleAlreadyRunningException;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleHandle;
import io.temporal.client.schedules.ScheduleOptions;

class MigrationReconcileScheduleTest {

  private final ScheduleClient schedules = mock(ScheduleClient.class);

  private MigrationReconcileSchedule schedule() {
    TemporalSettings temporal = mock(TemporalSettings.class);
    when(temporal.taskQueue()).thenReturn("run-worker");
    MigrationSettings settings = mock(MigrationSettings.class);
    when(settings.reconcileEvery()).thenReturn(Duration.ofSeconds(15));
    return new MigrationReconcileSchedule(schedules, temporal, settings);
  }

  @Test
  void createsTheScheduleOfTheMigrationReconcilerOneRoundAtATime() {
    ArgumentCaptor<Schedule> created = ArgumentCaptor.forClass(Schedule.class);

    assertEquals("criada",
        schedule().upsert(MigrationReconcileWorkflow.SCHEDULE_ID));

    verify(schedules).createSchedule(eq(MigrationReconcileWorkflow.SCHEDULE_ID),
        created.capture(), any(ScheduleOptions.class));
    Schedule sent = created.getValue();
    assertEquals(ScheduleOverlapPolicy.SCHEDULE_OVERLAP_POLICY_SKIP,
        sent.getPolicy().getOverlap());
    assertEquals(Duration.ofSeconds(15),
        sent.getSpec().getIntervals().get(0).getEvery());
    ScheduleActionStartWorkflow action = (ScheduleActionStartWorkflow) sent
        .getAction();
    assertEquals("MigrationReconcileWorkflow", action.getWorkflowType());
  }

  @Test
  void updatesTheScheduleThatAlreadyExists() {
    ScheduleHandle handle = mock(ScheduleHandle.class);
    when(schedules.createSchedule(anyString(), any(Schedule.class),
        any(ScheduleOptions.class))).thenThrow(
            new ScheduleAlreadyRunningException(new RuntimeException("já")));
    when(schedules.getHandle(MigrationReconcileWorkflow.SCHEDULE_ID))
        .thenReturn(handle);

    assertEquals("atualizada",
        schedule().upsert(MigrationReconcileWorkflow.SCHEDULE_ID));
  }
}
