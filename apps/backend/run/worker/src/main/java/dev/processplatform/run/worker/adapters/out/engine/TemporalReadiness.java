package dev.processplatform.run.worker.adapters.out.engine;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

import io.grpc.StatusRuntimeException;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.temporal.serviceclient.WorkflowServiceStubs;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Prontidão do worker diante do servidor do Temporal: pronto quando o
 * frontend responde que atende.
 *
 * <p>
 * NOTE: só o código do gRPC vai para o health, e não a mensagem do erro.
 */
@Readiness
@ApplicationScoped
public class TemporalReadiness implements HealthCheck {

  private static final String NAME = "temporal";

  private final WorkflowServiceStubs stubs;

  public TemporalReadiness(WorkflowServiceStubs stubs) {
    this.stubs = stubs;
  }

  @Override
  public HealthCheckResponse call() {
    try {
      ServingStatus status = stubs.healthCheck().getStatus();
      return HealthCheckResponse.named(NAME)
          .status(status == ServingStatus.SERVING)
          .withData("status", status.name()).build();
    } catch (StatusRuntimeException failure) {
      return HealthCheckResponse.named(NAME).down()
          .withData("status", failure.getStatus().getCode().name()).build();
    }
  }
}
