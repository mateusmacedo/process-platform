package dev.playground.run.worker.adapters.out.engine;

import static dev.playground.run.worker.FlociRuns.WAIT;
import static dev.playground.run.worker.FlociRuns.timelineOf;
import static dev.playground.run.worker.FlociRuns.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.run.core.domain.model.Closing;
import dev.playground.run.core.domain.model.Lifecycle;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.port.out.RunTimeline;
import dev.playground.run.core.domain.port.out.Runs;
import dev.playground.run.worker.FlociProfile;
import dev.playground.run.worker.FlociRuns;
import dev.playground.run.worker.adapters.in.engine.ClosedRunsCheck;
import dev.playground.run.worker.adapters.in.engine.ReconcileReport;
import dev.playground.run.worker.adapters.in.engine.ReconcileWindow;
import dev.playground.run.worker.adapters.in.queue.StartRequestedRoute;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.temporal.api.enums.v1.ScheduleOverlapPolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.schedules.ScheduleClient;
import io.temporal.client.schedules.ScheduleDescription;
import io.temporal.client.schedules.ScheduleHandle;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Prova contra o Floci e o Temporal local: uma execução terminada no motor
 * fica aberta na projeção, e o reconciliador, com a janela em volta dela, a
 * encerra com o {@code run.closed.v1}; a agenda do reconciliador é criada,
 * atualizada e apagada no servidor, com um id só da prova.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociReconcilerTest {

  @Inject
  StartRequestedRoute start;

  @Inject
  Runs runs;

  @Inject
  RunTimeline timeline;

  @Inject
  WorkflowClient client;

  @Inject
  ClosedRuns closedRuns;

  @Inject
  ClosedRunsCheck check;

  @Inject
  ReconcilerSchedule schedule;

  @Inject
  ScheduleClient schedules;

  private boolean visible(String runId, Instant since, Instant until) {
    Instant limit = Instant.now().plus(WAIT);
    boolean found = false;
    while (!found && Instant.now().isBefore(limit)) {
      found = closedRuns.between(since, until)
          .anyMatch(closed -> closed.runId().equals(runId));
      if (!found) {
        FlociRuns.pause();
      }
    }
    return found;
  }

  @Test
  void correctsTheOpenProjectionOfARunTheEngineTerminated() {
    Instant since = Instant.now().minus(Duration.ofMinutes(1));
    RunId run = new RunId(UUID.randomUUID().toString());
    start.deliver(FlociRuns.start(run.value())).await().atMost(WAIT);
    waitFor(runs, run, found -> !found.activations().isEmpty());

    client.newUntypedWorkflowStub(run.value()).terminate("prova");
    Instant until = Instant.now().plus(Duration.ofMinutes(1));
    boolean listed = visible(run.value(), since, until);
    ProcessRun stillOpen = runs.find(FlociRuns.workspace(), run).await()
        .atMost(WAIT);
    ReconcileReport report = check.reconcileClosed(new ReconcileWindow(
        since.toString(), until.toString(), "prove-reconcile-" + run.value()));
    ProcessRun corrected = runs.find(FlociRuns.workspace(), run).await()
        .atMost(WAIT);

    assertTrue(listed);
    assertEquals(Lifecycle.ACTIVE, stillOpen.lifecycle());
    assertTrue(report.corrected() >= 1, report::toString);
    Closing closing = corrected.closing().orElseThrow();
    assertEquals(Closing.Cause.FAILED, closing.cause());
    assertEquals(Optional.of("A execução foi encerrada no motor."),
        closing.reason());
    assertEquals("run.closed.v1", timelineOf(timeline, run).get(0));
  }

  @Test
  void createsUpdatesAndDeletesTheScheduleOnTheServer() {
    String id = "run-reconciler-prove-" + UUID.randomUUID();
    try {
      String created = schedule.upsert(id);
      String updated = schedule.upsert(id);
      ScheduleDescription described = schedules.getHandle(id).describe();

      assertEquals("criada", created);
      assertEquals("atualizada", updated);
      assertEquals(ScheduleOverlapPolicy.SCHEDULE_OVERLAP_POLICY_SKIP,
          described.getSchedule().getPolicy().getOverlap());
      assertEquals(Duration.ofMinutes(5), described.getSchedule().getSpec()
          .getIntervals().get(0).getEvery());
    } finally {
      ScheduleHandle handle = schedules.getHandle(id);
      handle.delete();
    }
  }
}
