package dev.playground.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.run.core.domain.model.Activation;
import dev.playground.run.core.domain.model.Actor;
import dev.playground.run.core.domain.model.Closing;
import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.Lifecycle;
import dev.playground.run.core.domain.model.PersonId;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.Runs;
import dev.playground.run.worker.FlociProfile;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Prova contra o Floci e o Temporal local: o mesmo
 * {@code run.start-requested.v1} entregue duas vezes inicia um workflow só,
 * que carrega o grafo por atividade e projeta a primeira etapa; a versão
 * desativada encerra a execução com falha e o motivo, sem workflow.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociRunStartTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(30);

  @Inject
  StartRequestedRoute route;

  @Inject
  Runs runs;

  @Inject
  WorkflowClient client;

  private static WorkspaceId workspace() {
    return new WorkspaceId(System.getenv("PROVE_WORKSPACE_ID"));
  }

  private static InboxMessage start(String runId, int version) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("cardId", "prove-card").put("boardId", "prove-board")
        .put("bindingKey", "prove").put("bindingVersion", 1)
        .put("processId", System.getenv("PROVE_PROCESS_ID"))
        .put("processVersion", version).put("trigger", "manual");
    body.putArray("milestones");
    String eventId = UUID.randomUUID().toString();
    return new InboxMessage(eventId, "run.start-requested.v1",
        workspace().value(),
        body, new CommandContext(Actor.of(new PersonId("prove")),
            new IdempotencyKey(eventId), "prove-hash", "prove-" + runId));
  }

  private ProcessRun waitFor(RunId run, Predicate<ProcessRun> condition) {
    Instant limit = Instant.now().plus(WAIT);
    ProcessRun found = runs.find(workspace(), run).await().atMost(WAIT);
    while ((found == null || !condition.test(found))
        && Instant.now().isBefore(limit)) {
      pause();
      found = runs.find(workspace(), run).await().atMost(WAIT);
    }
    return found;
  }

  private long workflowsWithId(String runId) {
    Instant limit = Instant.now().plus(WAIT);
    long count = 0;
    while (count == 0 && Instant.now().isBefore(limit)) {
      count = client.listExecutions("WorkflowId = '" + runId + "'").count();
      if (count == 0) {
        pause();
      }
    }
    return count;
  }

  private static void pause() {
    try {
      Thread.sleep(500);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  @Test
  void theSameStartDeliveredTwiceStartsOneWorkflowThatProjectsTheFirstStep() {
    String runId = UUID.randomUUID().toString();
    InboxMessage message = start(runId, 1);
    try {
      route.deliver(message).await().atMost(WAIT);
      route.deliver(message).await().atMost(WAIT);

      ProcessRun run = waitFor(new RunId(runId),
          found -> !found.activations().isEmpty());

      assertEquals(Lifecycle.ACTIVE, run.lifecycle());
      assertEquals(Optional.of("Prova do run"), run.processName());
      assertEquals(List.of("task-1"),
          run.activations().stream().map(Activation::step).toList());
      assertEquals(1, workflowsWithId(runId));
    } finally {
      client.newUntypedWorkflowStub(runId).terminate("fim do flociTest");
    }
  }

  @Test
  void aDeactivatedVersionClosesTheRunWithTheReasonAndNoWorkflow() {
    String runId = UUID.randomUUID().toString();

    route.deliver(start(runId, 2)).await().atMost(WAIT);

    ProcessRun run = waitFor(new RunId(runId), ProcessRun::isClosed);
    Closing closing = run.closing().orElseThrow();
    assertEquals(Closing.Cause.FAILED, closing.cause());
    assertEquals(
        Optional.of("A versão publicada do processo está desativada."),
        closing.reason());
    assertThrows(WorkflowNotFoundException.class,
        () -> client.newUntypedWorkflowStub(runId).describe());
  }
}
