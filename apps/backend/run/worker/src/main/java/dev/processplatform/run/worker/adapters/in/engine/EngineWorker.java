package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.jboss.logging.Logger;

import dev.processplatform.run.worker.adapters.out.engine.TemporalSettings;
import dev.processplatform.run.worker.adapters.out.engine.VersioningSettings;
import dev.processplatform.run.worker.config.LifecycleOrder;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.common.VersioningBehavior;
import io.temporal.common.WorkerDeploymentVersion;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerDeploymentOptions;
import io.temporal.worker.WorkerFactory;
import io.temporal.worker.WorkerOptions;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * O worker do Temporal no processo: registra na fila de tarefas o workflow
 * interpretador, o de verificação, os dos reconciliadores, o do vencimento das
 * mensagens guardadas e as atividades, começa a buscar tarefas na partida e
 * drena na parada. Antes de buscar, carrega o catálogo de atividades que o
 * workflow usa (ADR 0044).
 *
 * <p>
 * NOTE: na parada, a fábrica deixa de buscar tarefas e termina as que já
 * recebeu, até o prazo; o que passa dele é interrompido, e o servidor entrega
 * a tarefa a outro worker depois do timeout dela. Com o build id, o worker é
 * versionado (Worker Versioning, ADR 0029): cada workflow fica preso à versão
 * em que começou ({@code PINNED}), e um workflow novo só vai à versão que a
 * implantação marca como a corrente da deployment.
 */
@ApplicationScoped
public class EngineWorker {

  private static final Logger LOG = Logger.getLogger(EngineWorker.class);

  private final WorkerFactory factory;
  private final TemporalSettings settings;
  private final VersioningSettings versioning;
  private final RunActivities activities;
  private final ReconcilerActivities reconciler;
  private final MigrationReconcileActivities migrationReconcile;
  private final MessageExpiryActivities messageExpiry;

  public EngineWorker(WorkerFactory factory, TemporalSettings settings,
      VersioningSettings versioning, RunActivities activities,
      ReconcilerActivities reconciler,
      MigrationReconcileActivities migrationReconcile,
      MessageExpiryActivities messageExpiry) {
    this.factory = factory;
    this.settings = settings;
    this.versioning = versioning;
    this.activities = activities;
    this.reconciler = reconciler;
    this.migrationReconcile = migrationReconcile;
    this.messageExpiry = messageExpiry;
  }

  void start(
      @Observes @Priority(LifecycleOrder.ENGINE_START) StartupEvent event) {
    Worker worker = factory.newWorker(settings.taskQueue(),
        optionsOf(versioning));
    worker.registerWorkflowImplementationTypes(EchoVerification.class,
        InterpreterWorkflow.class, ClosedRunsReconciliation.class,
        MigrationReconciliation.class, RetainedMessagesExpiration.class);
    worker.registerActivitiesImplementations(activities, reconciler,
        migrationReconcile, messageExpiry);
    Set<String> catalog = ActivityCatalog.BUILT_IN.names();
    factory.start();
    LOG.infof(
        "Worker do Temporal ouvindo a fila de tarefas %s no namespace %s, versão %s, atividades %s",
        settings.taskQueue(), settings.namespace(),
        versioning.buildId()
            .map(build -> versioning.deploymentName() + ":" + build)
            .orElse("sem versionamento"),
        catalog);
  }

  static WorkerOptions optionsOf(VersioningSettings versioning) {
    WorkerOptions.Builder options = WorkerOptions.newBuilder();
    versioning.buildId()
        .ifPresent(build -> options.setDeploymentOptions(
            WorkerDeploymentOptions.newBuilder().setUseVersioning(true)
                .setVersion(new WorkerDeploymentVersion(
                    versioning.deploymentName(), build))
                .setDefaultVersioningBehavior(VersioningBehavior.PINNED)
                .build()));
    return options.build();
  }

  void drain(
      @Observes @Priority(LifecycleOrder.ENGINE_STOP) ShutdownEvent event) {
    if (!factory.isStarted()) {
      return;
    }
    factory.shutdown();
    factory.awaitTermination(settings.drainTimeout().toMillis(),
        TimeUnit.MILLISECONDS);
    if (factory.isTerminated()) {
      LOG.info("Worker do Temporal drenado: tarefas em curso terminadas");
      return;
    }
    LOG.warnf(
        "Worker do Temporal não drenou em %d s; tarefas em curso interrompidas",
        settings.drainTimeout().toSeconds());
    factory.shutdownNow();
  }
}
