package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowStub;

/** A entrega do sinal difundido ao workflow de uma execução. */
class SignalDeliveryTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final SignalBroadcast BROADCAST = new SignalBroadcast("evt-1",
      "parada", Map.of());

  private final WorkflowClient client = mock(WorkflowClient.class);
  private final WorkflowStub stub = mock(WorkflowStub.class);

  private boolean deliver() {
    when(client.newUntypedWorkflowStub("r-1")).thenReturn(stub);
    return new TemporalExecutionEngine(client, null)
        .deliver(new RunId("r-1"), BROADCAST).await().atMost(WAIT);
  }

  @Test
  void signalsTheWorkflowOfTheRun() {
    assertTrue(deliver());
    verify(stub).signal("signalBroadcast", BROADCAST);
  }

  @Test
  void theClosedRunIsNotAFailureAndDidNotReceive() {
    doThrow(new WorkflowNotFoundException(
        WorkflowExecution.getDefaultInstance(), "Interpreter", null))
        .when(stub).signal(any(String.class), any());

    assertFalse(deliver());
  }
}
