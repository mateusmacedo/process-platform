package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.worker.adapters.out.engine.TemporalSettings;
import dev.processplatform.run.worker.adapters.out.engine.VersioningSettings;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.temporal.client.ActivityCompletionClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.common.VersioningBehavior;
import io.temporal.common.WorkerDeploymentVersion;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.WorkerDeploymentOptions;
import io.temporal.worker.WorkerFactory;
import io.temporal.worker.WorkerOptions;

class EngineWorkerTest {

  private static final MigrationReconcileActivities MIGRATION_RECONCILER = () -> new MigrationRound(
      0, 0, 0);
  private static final MessageExpiryActivities MESSAGE_EXPIRY = () -> new MessageExpiryRound(
      3);
  private static final String TASK_QUEUE = "run-worker";

  private record Settings(String address, String namespace, String taskQueue,
      Duration drainTimeout) implements TemporalSettings {
  }

  private static final Settings SETTINGS = new Settings("localhost:7233",
      "process-platform-local", TASK_QUEUE, Duration.ofSeconds(5));

  private record Versioning(String deploymentName, Optional<String> buildId)
      implements
        VersioningSettings {
  }

  private static final Versioning UNVERSIONED = new Versioning("run-worker",
      Optional.empty());

  private static final RunActivities ACTIVITIES = new FakeActivities(
      VersionDocuments.missing(), mock(ActivityCompletionClient.class));
  private static final ReconcilerActivities RECONCILER = new FakeReconciler();

  private TestWorkflowEnvironment environment;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
  }

  @AfterEach
  void closeEnvironment() {
    environment.close();
  }

  @Test
  void runsTheVerificationWorkflowFromTheTaskQueue() {
    EngineWorker worker = new EngineWorker(environment.getWorkerFactory(),
        SETTINGS, UNVERSIONED, ACTIVITIES, RECONCILER, MIGRATION_RECONCILER,
        MESSAGE_EXPIRY);

    worker.start(new StartupEvent());
    VerificationWorkflow workflow = environment.getWorkflowClient()
        .newWorkflowStub(VerificationWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE)
                .setWorkflowId("verification-1").build());

    assertEquals("run-worker:abc", workflow.verify("abc"));
  }

  @Test
  void runsARoundOfTheExpiryOfTheRetainedMessages() {
    EngineWorker worker = new EngineWorker(environment.getWorkerFactory(),
        SETTINGS, UNVERSIONED, ACTIVITIES, RECONCILER, MIGRATION_RECONCILER,
        MESSAGE_EXPIRY);

    worker.start(new StartupEvent());
    MessageExpiryWorkflow workflow = environment.getWorkflowClient()
        .newWorkflowStub(MessageExpiryWorkflow.class,
            WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE)
                .setWorkflowId(MessageExpiryWorkflow.SCHEDULE_ID).build());

    assertEquals(new MessageExpiryRound(3), workflow.expire());
  }

  @Test
  void pinsEachWorkflowToTheVersionOfTheImageWhenItHasABuildId() {
    WorkerOptions options = EngineWorker.optionsOf(
        new Versioning("run-worker", Optional.of("sha-abc1234-9f8e7d6c5b4a")));

    WorkerDeploymentOptions deployment = options.getDeploymentOptions();
    assertTrue(deployment.isUsingVersioning());
    assertEquals(
        new WorkerDeploymentVersion("run-worker", "sha-abc1234-9f8e7d6c5b4a"),
        deployment.getVersion());
    assertEquals(VersioningBehavior.PINNED,
        deployment.getDefaultVersioningBehavior());
  }

  @Test
  void staysUnversionedWithoutABuildId() {
    WorkerOptions options = EngineWorker.optionsOf(UNVERSIONED);

    assertNull(options.getDeploymentOptions());
  }

  @Test
  void drainsTheTasksInProgressOnShutdown() {
    WorkerFactory factory = environment.getWorkerFactory();
    EngineWorker worker = new EngineWorker(factory, SETTINGS, UNVERSIONED,
        ACTIVITIES, RECONCILER, MIGRATION_RECONCILER, MESSAGE_EXPIRY);
    worker.start(new StartupEvent());

    worker.drain(new ShutdownEvent());

    assertTrue(factory.isTerminated());
  }

  @Test
  void skipsTheDrainWhenTheWorkerNeverStarted() {
    WorkerFactory factory = mock(WorkerFactory.class);
    EngineWorker worker = new EngineWorker(factory, SETTINGS, UNVERSIONED,
        ACTIVITIES, RECONCILER, MIGRATION_RECONCILER, MESSAGE_EXPIRY);

    worker.drain(new ShutdownEvent());

    verify(factory, never()).shutdown();
  }

  @Test
  void interruptsTheTasksThatOutlastTheDrain() {
    WorkerFactory factory = mock(WorkerFactory.class);
    when(factory.isStarted()).thenReturn(true);
    when(factory.isTerminated()).thenReturn(false);
    EngineWorker worker = new EngineWorker(factory, SETTINGS, UNVERSIONED,
        ACTIVITIES, RECONCILER, MIGRATION_RECONCILER, MESSAGE_EXPIRY);

    worker.drain(new ShutdownEvent());

    verify(factory).shutdown();
    verify(factory).awaitTermination(anyLong(), eq(TimeUnit.MILLISECONDS));
    verify(factory).shutdownNow();
  }
}
