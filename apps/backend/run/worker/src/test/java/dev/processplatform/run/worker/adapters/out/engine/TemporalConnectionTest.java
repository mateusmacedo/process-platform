package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import io.opentelemetry.api.OpenTelemetry;
import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.worker.WorkerFactory;

class TemporalConnectionTest {

  private record Settings(String address, String namespace, String taskQueue,
      Duration drainTimeout) implements TemporalSettings {
  }

  private static final Settings SETTINGS = new Settings("localhost:1",
      "process-platform-local", "run-worker", Duration.ofSeconds(5));

  private final TemporalConnection connection = new TemporalConnection();

  @Test
  void pointsTheConnectionAtTheConfiguredServerWithoutConnecting() {
    WorkflowServiceStubs stubs = connection.serviceStubs(SETTINGS);

    assertEquals("localhost:1", stubs.getOptions().getTarget());
    connection.close(stubs);
    assertTrue(stubs.isShutdown());
  }

  @Test
  void bindsTheClientToTheNamespaceAndTheFactoryToTheClient() {
    WorkflowServiceStubs stubs = connection.serviceStubs(SETTINGS);

    WorkflowTracing tracing = new WorkflowTracing(OpenTelemetry.noop(), true);
    WorkflowClient client = connection.workflowClient(stubs, SETTINGS,
        tracing);
    WorkerFactory factory = connection.workerFactory(client, tracing);

    assertEquals("process-platform-local", client.getOptions().getNamespace());
    assertSame(client, factory.getWorkflowClient());
    connection.close(stubs);
  }

  @Test
  void forcesTheCloseOfAConnectionThatHangs() {
    WorkflowServiceStubs stubs = mock(WorkflowServiceStubs.class);
    when(stubs.awaitTermination(anyLong(), eq(TimeUnit.MILLISECONDS)))
        .thenReturn(false);

    connection.close(stubs);

    verify(stubs).shutdown();
    verify(stubs).shutdownNow();
  }
}
