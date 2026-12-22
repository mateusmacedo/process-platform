package dev.processplatform.run.worker.adapters.out.engine;

import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.WorkerFactory;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * Nos testes com Quarkus, o Temporal é o servidor em memória do
 * {@code temporal-testing}, com o tempo saltável; os produtores daqui
 * substituem os da {@link TemporalConnection}.
 */
@ApplicationScoped
public class TestTemporal {

  private static final TestWorkflowEnvironment ENVIRONMENT = TestWorkflowEnvironment
      .newInstance();

  @Produces
  @ApplicationScoped
  @Alternative
  @Priority(1)
  WorkflowServiceStubs serviceStubs() {
    return ENVIRONMENT.getWorkflowServiceStubs();
  }

  @Produces
  @ApplicationScoped
  @Alternative
  @Priority(1)
  WorkflowClient workflowClient() {
    return ENVIRONMENT.getWorkflowClient();
  }

  /**
   * WHY: {@code Singleton}, porque a {@code WorkerFactory} do SDK é
   * {@code final} e tem construtor privado, como na {@link TemporalConnection}.
   */
  @Produces
  @Singleton
  @Alternative
  @Priority(1)
  WorkerFactory workerFactory() {
    return ENVIRONMENT.getWorkerFactory();
  }
}
