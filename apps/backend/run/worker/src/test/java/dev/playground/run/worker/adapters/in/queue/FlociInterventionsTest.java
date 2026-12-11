package dev.playground.run.worker.adapters.in.queue;

import static dev.playground.run.worker.FlociRuns.WAIT;
import static dev.playground.run.worker.FlociRuns.command;
import static dev.playground.run.worker.FlociRuns.completion;
import static dev.playground.run.worker.FlociRuns.timelineOf;
import static dev.playground.run.worker.FlociRuns.waitFor;
import static dev.playground.run.worker.FlociRuns.workspace;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.run.core.application.service.InterventionRequest;
import dev.playground.run.core.application.service.RequestCancellation;
import dev.playground.run.core.application.service.RequestPause;
import dev.playground.run.core.application.service.RequestResumption;
import dev.playground.run.core.application.service.RunTarget;
import dev.playground.run.core.domain.model.Activation;
import dev.playground.run.core.domain.model.Closing;
import dev.playground.run.core.domain.model.CommandRequest;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.Lifecycle;
import dev.playground.run.core.domain.model.PersonId;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.RunPermission;
import dev.playground.run.core.domain.model.WorkspaceGrants;
import dev.playground.run.core.domain.port.out.Grants;
import dev.playground.run.core.domain.port.out.RunTimeline;
import dev.playground.run.core.domain.port.out.Runs;
import dev.playground.run.worker.FlociProfile;
import dev.playground.run.worker.FlociRuns;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import jakarta.inject.Inject;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Prova contra o Floci e o Temporal local: o pedido gravado pelo caso de uso
 * da API, com o comando interno entregue à rota da fila de entrada, cancela
 * uma execução que espera uma tarefa, e pausa e retoma outra, com a decisão
 * recusada durante a pausa e a etapa concluída antes dela preservada.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociInterventionsTest {

  private static final Grants MANAGER = workspace -> Uni.createFrom()
      .item(new WorkspaceGrants(workspace, new PersonId(FlociRuns.PERSON),
          Set.of(RunPermission.MANAGE)));

  @Inject
  StartRequestedRoute start;

  @Inject
  TaskDecidedRoute decisions;

  @Inject
  InboxRoutes routes;

  @Inject
  Runs runs;

  @Inject
  RunTimeline timeline;

  @Inject
  WorkflowClient client;

  private static InterventionRequest request(RunId run, String reason) {
    return new InterventionRequest(new RunTarget(workspace(), run),
        Optional.ofNullable(reason), new CommandRequest(
            new IdempotencyKey("prove-" + UUID.randomUUID()), "prove-hash",
            "prove-" + run.value()));
  }

  private void deliver(String type, RunId run) {
    routes.find(type).orElseThrow().deliver(command(type, run.value()))
        .await().atMost(WAIT);
  }

  private ProcessRun started(RunId run) {
    start.deliver(FlociRuns.start(run.value())).await().atMost(WAIT);
    return waitFor(runs, run, found -> !found.activations().isEmpty());
  }

  private WorkflowExecutionStatus statusOf(RunId run) {
    Instant limit = Instant.now().plus(WAIT);
    WorkflowExecutionStatus status = client
        .newUntypedWorkflowStub(run.value()).describe().getStatus();
    while (status == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING
        && Instant.now().isBefore(limit)) {
      FlociRuns.pause();
      status = client.newUntypedWorkflowStub(run.value()).describe()
          .getStatus();
    }
    return status;
  }

  @Test
  void cancelsARunWaitingForATask() {
    RunId run = new RunId(UUID.randomUUID().toString());
    started(run);

    ProcessRun requested = new RequestCancellation(MANAGER, runs,
        Clock.systemUTC()).execute(request(run, "Pedido duplicado")).await()
        .atMost(WAIT);
    deliver("run.cancel-requested.v1", run);
    ProcessRun closed = waitFor(runs, run, ProcessRun::isClosed);

    assertEquals(Lifecycle.CANCELLING, requested.lifecycle());
    Closing closing = closed.closing().orElseThrow();
    assertEquals(Closing.Cause.CANCELLED, closing.cause());
    assertEquals(Optional.of("Pedido duplicado"), closing.reason());
    assertTrue(closed.activations().isEmpty());
    assertEquals(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_CANCELED,
        statusOf(run));
    List<String> types = timelineOf(timeline, run);
    assertEquals("run.closed.v1", types.get(0));
    assertTrue(types.contains("run.cancel-requested.v1"), types::toString);
  }

  @Test
  void pausesAndResumesKeepingTheStepConcludedBeforeThePause() {
    RunId run = new RunId(UUID.randomUUID().toString());
    ProcessRun first = started(run);
    decisions.deliver(completion(run.value(), first.activations().get(0)))
        .await().atMost(WAIT);
    ProcessRun second = waitFor(runs, run, found -> found.activations()
        .stream().anyMatch(step -> step.step().equals("task-2")));
    Activation conferral = second.activations().get(0);

    new RequestPause(MANAGER, runs, Clock.systemUTC())
        .execute(request(run, "Aguardar o fornecedor")).await().atMost(WAIT);
    deliver("run.pause-requested.v1", run);
    ProcessRun paused = waitFor(runs, run,
        found -> found.lifecycle() == Lifecycle.PAUSED);
    decisions.deliver(completion(run.value(), conferral)).await()
        .atMost(WAIT);
    List<String> whilePaused = timelineOf(timeline, run);
    new RequestResumption(MANAGER, runs, Clock.systemUTC())
        .execute(request(run, null)).await().atMost(WAIT);
    deliver("run.resume-requested.v1", run);
    ProcessRun resumed = waitFor(runs, run,
        found -> found.lifecycle() == Lifecycle.ACTIVE);
    decisions.deliver(completion(run.value(), conferral)).await()
        .atMost(WAIT);
    ProcessRun completed = waitFor(runs, run, ProcessRun::isClosed);

    assertEquals(Lifecycle.PAUSED, paused.lifecycle());
    assertEquals("run.decision-rejected.v1", whilePaused.get(0));
    assertEquals(List.of("task-2"),
        resumed.activations().stream().map(Activation::step).toList());
    assertEquals(Closing.Cause.COMPLETED,
        completed.closing().orElseThrow().cause());
    List<String> types = timelineOf(timeline, run);
    assertTrue(types.containsAll(List.of("run.pause-requested.v1",
        "run.paused.v1", "run.resume-requested.v1", "run.resumed.v1")),
        types::toString);
  }
}
