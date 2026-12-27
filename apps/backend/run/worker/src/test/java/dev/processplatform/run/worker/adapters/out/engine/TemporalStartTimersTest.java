package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.TimerEnd;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.TimerStartRig;
import dev.processplatform.run.worker.adapters.in.engine.WorkflowRig;
import io.smallrye.mutiny.groups.UniAwait;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowStub;

/** Os agendamentos dos Inícios por tempo armados e encerrados no Temporal. */
class TemporalStartTimersTest {

  private static final String REPORT = "dev.processplatform.run.worker.adapters.in.engine.TimerStartReport";
  private static final Duration WAIT = Duration.ofSeconds(10);
  private static final BindingRef BINDING = StartSamples.BINDING;
  private static final BindingRef NEWER = new BindingRef(BINDING.key(),
      BINDING.version() + 1);
  private static final StartSubscription TWICE = StartSamples.byCycle("t",
      "R2/PT1H");
  private static final StartSubscription HOURLY = StartSamples.byCycle("t",
      "R/PT1H");
  private static final String ONE_PM = "b-1/k-buy/t/2026-12-10T13:00:00Z";
  private static final String TWO_PM = "b-1/k-buy/t/2026-12-10T14:00:00Z";

  private record Settings(String address, String namespace, String taskQueue,
      Duration drainTimeout) implements TemporalSettings {
  }

  private static TemporalStartTimers timersOn(WorkflowClient client) {
    return new TemporalStartTimers(client, new Settings("localhost:7233",
        "test", WorkflowRig.QUEUE, Duration.ofSeconds(5)));
  }

  private static void arm(TimerStartRig rig, BindingRef binding,
      StartSubscription timer, int occurrences) {
    timersOn(rig.client()).arm(StartSamples.bindingOf(binding, timer), timer,
        occurrences, "evt-activated").await().atMost(WAIT);
  }

  private static UniAwait<Void> closing(WorkflowClient client,
      TimerEnd reason) {
    return timersOn(client).close(StartSamples.WORKSPACE, StartSamples.BOARD,
        BINDING, "t", reason).await();
  }

  @Test
  void theStartHasOneTimerWithTheWorkspaceToSearchBy() {
    try (TimerStartRig rig = new TimerStartRig()) {
      arm(rig, BINDING, TWICE, 0);
      arm(rig, BINDING, TWICE, 0);
      String workspace = rig.stub().describe().getTypedSearchAttributes()
          .get(TemporalExecutionEngine.WORKSPACE);
      rig.awaitEnd();

      assertEquals(StartSamples.WORKSPACE.value(), workspace);
      assertEquals(List.of(ONE_PM + " v3", TWO_PM + " v3"), rig.fired());
      assertEquals(StartSamples.WORKSPACE.value(), rig.stub().describe()
          .getTypedSearchAttributes().get(TemporalExecutionEngine.WORKSPACE));
    }
  }

  @Test
  void theNewerVersionReachesTheTimerThatIsOpen() {
    try (TimerStartRig rig = new TimerStartRig()) {
      arm(rig, BINDING, TWICE, 0);
      rig.sleep(Duration.ofMinutes(90));
      arm(rig, NEWER, TWICE, 0);
      rig.awaitEnd();

      assertEquals(List.of(ONE_PM + " v3", TWO_PM + " v4"), rig.fired());
    }
  }

  @Test
  void theStartThatComesBackGoesOnFromItsCountAfterTheClosing() {
    try (TimerStartRig rig = new TimerStartRig()) {
      arm(rig, BINDING, TWICE, 0);
      rig.sleep(Duration.ofMinutes(90));
      closing(rig.client(), TimerEnd.REPLACED).atMost(WAIT);
      rig.awaitEnd();
      arm(rig, NEWER, TWICE, 1);
      rig.awaitEnd();

      assertEquals(List.of(ONE_PM + " v3", TWO_PM + " v4"), rig.fired());
    }
  }

  @Test
  void theClosingEndsTheTimerWithTheReasonGiven() {
    try (CapturedLog log = CapturedLog.of(REPORT);
        TimerStartRig rig = new TimerStartRig()) {
      arm(rig, BINDING, HOURLY, 0);
      closing(rig.client(), TimerEnd.WORKSPACE_DELETED).atMost(WAIT);
      rig.awaitEnd();

      assertEquals(List.of(), rig.fired());
      assertTrue(log.lineStartingWith("Agendamento de Início encerrado")
          .getFormattedMessage().contains("motivo=workspace_deleted"));
    }
  }

  @Test
  void closingWhatIsNotScheduledIsNotAFailure() {
    try (TimerStartRig rig = new TimerStartRig()) {
      closing(rig.client(), TimerEnd.REMOVED).atMost(WAIT);

      assertEquals(List.of(), rig.fired());
    }
  }

  @Test
  void anotherFailureOfTheClosingGoesThrough() {
    WorkflowClient client = mock(WorkflowClient.class);
    WorkflowStub stub = mock(WorkflowStub.class);
    when(client.newUntypedWorkflowStub(TimerStartRig.ID)).thenReturn(stub);
    doThrow(new IllegalStateException("temporal down")).when(stub)
        .signal(any(String.class), any());
    UniAwait<Void> closing = closing(client, TimerEnd.REMOVED);

    assertThrows(IllegalStateException.class, () -> closing.atMost(WAIT));
  }
}
