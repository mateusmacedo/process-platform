package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.worker.adapters.in.engine.MessageExpiryWorkflow;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.client.schedules.Schedule;
import io.temporal.client.schedules.ScheduleActionStartWorkflow;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleOptions;

/** O registro da agenda do vencimento das mensagens guardadas. */
class MessageExpiryScheduleTest {

  private final ScheduleClient schedules = mock(ScheduleClient.class);

  private MessageExpirySchedule schedule(boolean enabled) {
    TemporalSettings temporal = mock(TemporalSettings.class);
    when(temporal.taskQueue()).thenReturn("run-worker");
    MessageExpirySettings settings = mock(MessageExpirySettings.class);
    when(settings.enabled()).thenReturn(enabled);
    when(settings.every()).thenReturn(Duration.ofMinutes(1));
    return new MessageExpirySchedule(schedules, temporal, settings);
  }

  @Test
  void createsTheScheduleOfTheExpiryRound() {
    ArgumentCaptor<Schedule> created = ArgumentCaptor.forClass(Schedule.class);

    assertEquals("criada",
        schedule(true).upsert(MessageExpiryWorkflow.SCHEDULE_ID));

    verify(schedules).createSchedule(eq("run-message-expiry"),
        created.capture(), any(ScheduleOptions.class));
    Schedule sent = created.getValue();
    assertEquals(Duration.ofMinutes(1),
        sent.getSpec().getIntervals().get(0).getEvery());
    ScheduleActionStartWorkflow action = (ScheduleActionStartWorkflow) sent
        .getAction();
    assertEquals("MessageExpiryWorkflow", action.getWorkflowType());
    assertEquals("run-worker", action.getOptions().getTaskQueue());
  }

  @Test
  void registersOnStartupInTheBackground() {
    MessageExpirySchedule schedule = schedule(true);

    schedule.register(new StartupEvent());

    verify(schedules, timeout(10_000)).createSchedule(
        eq("run-message-expiry"), any(Schedule.class),
        any(ScheduleOptions.class));
    schedule.stop(new ShutdownEvent());
  }

  @Test
  void leavesTheScheduleAloneWhenItIsOff() {
    MessageExpirySchedule schedule = schedule(false);

    schedule.register(new StartupEvent());
    schedule.stop(new ShutdownEvent());

    verifyNoInteractions(schedules);
  }
}
