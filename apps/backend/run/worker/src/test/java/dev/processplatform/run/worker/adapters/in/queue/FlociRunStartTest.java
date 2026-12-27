package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.worker.FlociProfile;
import dev.processplatform.run.worker.FlociRuns;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowStub;
import jakarta.inject.Inject;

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
    return start(runId, version, Actor.of(new PersonId("prove")));
  }

  private static InboxMessage start(String runId, int version, Actor by) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("cardId", "prove-card").put("boardId", "prove-board")
        .put("bindingKey", "prove").put("bindingVersion", 1)
        .put("processId", System.getenv("PROVE_PROCESS_ID"))
        .put("processVersion", version).put("trigger", "manual");
    body.putArray("milestones");
    String eventId = UUID.randomUUID().toString();
    return new InboxMessage(eventId, "run.start-requested.v1",
        workspace().value(),
        body, new CommandContext(by, new IdempotencyKey(eventId),
            "prove-hash", "prove-" + runId));
  }

  private long workflowsWithId(String runId) {
    return FlociRuns.polled(
        () -> client.listExecutions("WorkflowId = '" + runId + "'").count(),
        count -> count > 0, WAIT);
  }

  @Test
  void theSameStartDeliveredTwiceStartsOneWorkflowThatProjectsTheFirstStep() {
    String runId = UUID.randomUUID().toString();
    InboxMessage message = start(runId, 1);
    try {
      route.deliver(message).await().atMost(WAIT);
      route.deliver(message).await().atMost(WAIT);

      ProcessRun run = FlociRuns.waitFor(runs, new RunId(runId),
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

  /**
   * NOTE: no início por evento o autor do pedido é o sistema, o mesmo das
   * gravações do motor, e o recibo da tabela é por autor e chave.
   */
  @Test
  void aStartAskedByTheSystemAlsoProjectsTheFirstStep() {
    String runId = UUID.randomUUID().toString();
    try {
      route.deliver(start(runId, 1, Actor.system())).await().atMost(WAIT);

      ProcessRun run = FlociRuns.waitFor(runs, new RunId(runId),
          found -> !found.activations().isEmpty());

      assertEquals(List.of("task-1"),
          run.activations().stream().map(Activation::step).toList());
    } finally {
      client.newUntypedWorkflowStub(runId).terminate("fim do flociTest");
    }
  }

  @Test
  void aDeactivatedVersionClosesTheRunWithTheReasonAndNoWorkflow() {
    String runId = UUID.randomUUID().toString();

    route.deliver(start(runId, 2)).await().atMost(WAIT);

    ProcessRun run = FlociRuns.waitFor(runs, new RunId(runId),
        ProcessRun::isClosed);
    Closing closing = run.closing().orElseThrow();
    assertEquals(Closing.Cause.FAILED, closing.cause());
    assertEquals(
        Optional.of("A versão publicada do processo está desativada."),
        closing.reason());
    WorkflowStub workflow = client.newUntypedWorkflowStub(runId);
    assertThrows(WorkflowNotFoundException.class, workflow::describe);
  }
}
