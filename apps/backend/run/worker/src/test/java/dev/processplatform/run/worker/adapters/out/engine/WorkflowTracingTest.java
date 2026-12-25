package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.worker.adapters.in.engine.CorrelatedLines;
import io.opentelemetry.api.OpenTelemetry;
import io.temporal.common.interceptors.WorkerInterceptor;

class WorkflowTracingTest {

  @Test
  void registersNoInterceptorWithoutACollector() {
    WorkflowTracing tracing = new WorkflowTracing(OpenTelemetry.noop(), true);

    assertEquals(0, tracing.clientInterceptors().length);
    assertEquals(0, tracing.workerInterceptors().length);
  }

  @Test
  void keepsTheKeysInTheLinesWithAndWithoutACollector() {
    WorkerInterceptor[] untraced = TemporalConnection.interceptorsWith(
        new WorkflowTracing(OpenTelemetry.noop(), true));
    WorkerInterceptor[] traced = TemporalConnection.interceptorsWith(
        new WorkflowTracing(OpenTelemetry.noop(), false));

    assertEquals(1, untraced.length);
    assertInstanceOf(CorrelatedLines.class, untraced[0]);
    assertEquals(2, traced.length);
    assertInstanceOf(CorrelatedLines.class, traced[1]);
  }
}
