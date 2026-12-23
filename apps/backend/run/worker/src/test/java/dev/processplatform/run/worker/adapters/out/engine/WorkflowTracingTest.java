package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.opentelemetry.api.OpenTelemetry;

class WorkflowTracingTest {

  @Test
  void registersNoInterceptorWithoutACollector() {
    WorkflowTracing tracing = new WorkflowTracing(OpenTelemetry.noop(), true);

    assertEquals(0, tracing.clientInterceptors().length);
    assertEquals(0, tracing.workerInterceptors().length);
  }
}
