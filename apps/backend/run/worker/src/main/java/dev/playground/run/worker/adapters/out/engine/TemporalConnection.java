package dev.playground.run.worker.adapters.out.engine;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.jboss.logging.Logger;

/**
 * A cola do SDK do Temporal com o CDI (ADR 0029): a conexão com o servidor, o
 * cliente do namespace, o das agendas e a fábrica de workers, um de cada no
 * processo. Só os
 * adaptadores do motor os usam; o núcleo fala com o motor pela porta
 * {@code ExecutionEngine}.
 *
 * <p>
 * NOTE: a conexão é preguiçosa: com o servidor fora do ar, o worker sobe, a
 * prontidão fica em baixa e o SDK tenta de novo sozinho.
 */
@ApplicationScoped
public class TemporalConnection {

  private static final Logger LOG = Logger.getLogger(TemporalConnection.class);

  // WHY: toda chamada externa tem prazo; a conferência de saúde é rápida e
  // não deve prender o /health.
  private static final Duration HEALTH_CHECK_TIMEOUT = Duration.ofSeconds(2);
  private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(5);

  @Produces
  @ApplicationScoped
  WorkflowServiceStubs serviceStubs(TemporalSettings settings) {
    WorkflowServiceStubsOptions options = WorkflowServiceStubsOptions
        .newBuilder().setTarget(settings.address())
        .setHealthCheckTimeout(HEALTH_CHECK_TIMEOUT).build();
    return WorkflowServiceStubs.newServiceStubs(options);
  }

  void close(@Disposes WorkflowServiceStubs stubs) {
    stubs.shutdown();
    if (!stubs.awaitTermination(CLOSE_TIMEOUT.toMillis(),
        TimeUnit.MILLISECONDS)) {
      LOG.warnf("Conexão com o Temporal não fechou em %d s; encerrando à força",
          CLOSE_TIMEOUT.toSeconds());
      stubs.shutdownNow();
    }
  }

  @Produces
  @ApplicationScoped
  WorkflowClient workflowClient(WorkflowServiceStubs stubs,
      TemporalSettings settings) {
    WorkflowClientOptions options = WorkflowClientOptions.newBuilder()
        .setNamespace(settings.namespace()).build();
    return WorkflowClient.newInstance(stubs, options);
  }

  /**
   * WHY: {@code Singleton}, porque a {@code WorkerFactory} do SDK é
   * {@code final} e tem construtor privado: um escopo normal pediria reescrever
   * o bytecode da classe do Temporal para o proxy.
   */
  @Produces
  @Singleton
  WorkerFactory workerFactory(WorkflowClient client) {
    return WorkerFactory.newInstance(client);
  }

  @Produces
  @ApplicationScoped
  ScheduleClient scheduleClient(WorkflowServiceStubs stubs,
      TemporalSettings settings) {
    ScheduleClientOptions options = ScheduleClientOptions.newBuilder()
        .setNamespace(settings.namespace()).build();
    return ScheduleClient.newInstance(stubs, options);
  }
}
