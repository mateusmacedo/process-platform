package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.eclipse.microprofile.health.HealthCheckResponse;
import org.junit.jupiter.api.Test;

import io.grpc.Status;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.temporal.serviceclient.WorkflowServiceStubs;

class TemporalReadinessTest {

  private final WorkflowServiceStubs stubs = mock(WorkflowServiceStubs.class);
  private final TemporalReadiness readiness = new TemporalReadiness(stubs);

  private void serverAnswers(ServingStatus status) {
    when(stubs.healthCheck()).thenReturn(io.grpc.health.v1.HealthCheckResponse
        .newBuilder().setStatus(status).build());
  }

  @Test
  void isReadyWhenTheServerServes() {
    serverAnswers(ServingStatus.SERVING);

    HealthCheckResponse response = readiness.call();

    assertEquals(HealthCheckResponse.Status.UP, response.getStatus());
    assertEquals("SERVING", response.getData().orElseThrow().get("status"));
  }

  @Test
  void isNotReadyWhenTheServerDoesNotServe() {
    serverAnswers(ServingStatus.NOT_SERVING);

    assertEquals(HealthCheckResponse.Status.DOWN,
        readiness.call().getStatus());
  }

  @Test
  void isNotReadyWhenTheServerIsUnreachable() {
    when(stubs.healthCheck())
        .thenThrow(Status.UNAVAILABLE.withDescription("sem rota")
            .asRuntimeException());

    HealthCheckResponse response = readiness.call();

    assertEquals(HealthCheckResponse.Status.DOWN, response.getStatus());
    assertEquals("UNAVAILABLE",
        response.getData().orElseThrow().get("status"));
  }
}
