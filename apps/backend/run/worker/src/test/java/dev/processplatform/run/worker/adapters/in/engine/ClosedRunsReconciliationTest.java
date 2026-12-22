package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;

/**
 * A rodada do reconciliador: a primeira confere as últimas 24 h, e cada uma
 * das seguintes parte de onde a anterior parou, com a folga da visibilidade.
 */
class ClosedRunsReconciliationTest {

  private static final String QUEUE = "run-worker";

  private final FakeReconciler reconciler = new FakeReconciler();
  private TestWorkflowEnvironment environment;

  @BeforeEach
  void startTheServer() {
    environment = TestWorkflowEnvironment.newInstance();
    Worker worker = environment.newWorker(QUEUE);
    worker.registerWorkflowImplementationTypes(
        ClosedRunsReconciliation.class);
    worker.registerActivitiesImplementations(reconciler);
    environment.start();
  }

  @AfterEach
  void stopTheServer() {
    environment.close();
  }

  private ReconcilerWorkflow stub(WorkflowOptions.Builder options) {
    return environment.getWorkflowClient().newWorkflowStub(
        ReconcilerWorkflow.class, options.setTaskQueue(QUEUE).build());
  }

  @Test
  void theFirstRoundLooksBackADayUpToAMinuteAgo() {
    reconciler.answer(new ReconcileReport(2, 1));
    Instant before = Instant.ofEpochMilli(environment.currentTimeMillis());

    ReconcileRound round = stub(WorkflowOptions.newBuilder()
        .setWorkflowId("run-reconciler-1")).reconcile();

    ReconcileWindow window = reconciler.windows().get(0);
    Instant until = Instant.parse(window.until());
    assertEquals(ClosedRunsReconciliation.FIRST_LOOKBACK,
        Duration.between(Instant.parse(window.since()), until));
    assertTrue(!until.isAfter(before));
    assertEquals("run-reconciler-1", window.correlationId());
    assertEquals(new ReconcileRound(window.until(), 2, 1), round);
  }

  @Test
  void eachRoundStartsWhereThePreviousOneStopped() {
    ReconcilerWorkflow rounds = stub(WorkflowOptions.newBuilder()
        .setWorkflowId("run-reconciler-cron")
        .setCronSchedule("*/5 * * * *"));

    WorkflowClient.start(rounds::reconcile);
    environment.sleep(Duration.ofMinutes(16));

    List<ReconcileWindow> windows = reconciler.windows();
    assertTrue(windows.size() >= 2, () -> "rodadas: " + windows);
    assertEquals(windows.get(0).until(), windows.get(1).since());
    environment.getWorkflowClient()
        .newUntypedWorkflowStub("run-reconciler-cron").terminate("fim");
  }
}
