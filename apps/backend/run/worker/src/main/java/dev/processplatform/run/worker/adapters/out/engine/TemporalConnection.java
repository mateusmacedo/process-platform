package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.jboss.logging.Logger;

import dev.processplatform.run.worker.adapters.in.engine.CorrelatedLines;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleClientOptions;
import io.temporal.common.interceptors.WorkerInterceptor;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import io.temporal.worker.WorkerFactoryOptions;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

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

  private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(5);

  @Produces
  @ApplicationScoped
  WorkflowServiceStubs serviceStubs(TemporalSettings settings) {
    WorkflowServiceStubsOptions options = WorkflowServiceStubsOptions
        .newBuilder().setTarget(settings.address())
        .build();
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
      TemporalSettings settings, WorkflowTracing tracing) {
    WorkflowClientOptions options = WorkflowClientOptions.newBuilder()
        .setNamespace(settings.namespace())
        .setInterceptors(tracing.clientInterceptors()).build();
    return WorkflowClient.newInstance(stubs, options);
  }

  /**
   * WHY: {@code Singleton}, porque a {@code WorkerFactory} do SDK é
   * {@code final} e tem construtor privado: um escopo normal pediria reescrever
   * o bytecode da classe do Temporal para o proxy.
   */
  @Produces
  @Singleton
  WorkerFactory workerFactory(WorkflowClient client,
      WorkflowTracing tracing) {
    return WorkerFactory.newInstance(client, WorkerFactoryOptions.newBuilder()
        .setWorkerInterceptors(interceptorsWith(tracing)).build());
  }

  /** As chaves de correlação entram nas linhas também com o trace desligado. */
  static WorkerInterceptor[] interceptorsWith(WorkflowTracing tracing) {
    List<WorkerInterceptor> interceptors = new ArrayList<>(
        List.of(tracing.workerInterceptors()));
    interceptors.add(new CorrelatedLines());
    return interceptors.toArray(WorkerInterceptor[]::new);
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
