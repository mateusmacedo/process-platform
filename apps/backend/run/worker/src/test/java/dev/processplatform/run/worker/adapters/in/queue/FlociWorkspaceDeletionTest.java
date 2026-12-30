package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.FlociRuns.WAIT;
import static dev.processplatform.run.worker.FlociRuns.command;
import static dev.processplatform.run.worker.FlociRuns.polled;
import static dev.processplatform.run.worker.FlociRuns.timelineOf;
import static dev.processplatform.run.worker.FlociRuns.waitFor;
import static dev.processplatform.run.worker.FlociRuns.workspace;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.worker.FlociProfile;
import dev.processplatform.run.worker.FlociRuns;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import jakarta.inject.Inject;

/**
 * Prova contra o Floci e o Temporal local: a exclusão do workspace, entregue
 * à rota da fila de entrada, deixa a execução aberta em cancelamento em nome
 * do sistema, o pedido que o publicador levaria ao worker cancela o workflow, e
 * o workspace sem execução sai sem falha.
 *
 * <p>
 * NOTE: a lista das execuções é eventual, e por isso a mesma mensagem é
 * entregue de novo até a execução aparecer; a repetição não cancela duas vezes.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociWorkspaceDeletionTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Inject
  StartRequestedRoute start;

  @Inject
  InboxRoutes routes;

  @Inject
  Runs runs;

  @Inject
  RunTimeline timeline;

  @Inject
  WorkflowClient client;

  private static InboxMessage deletion(String workspaceId, String eventId) {
    ObjectNode body = JSON.createObjectNode().put("workspaceId", workspaceId)
        .put("deletedBy", FlociRuns.PERSON);
    return new InboxMessage(eventId, "workspace.deleted.v1", workspaceId, body,
        new CommandContext(Actor.of(new PersonId(FlociRuns.PERSON)),
            new IdempotencyKey(eventId), "prove-hash-" + eventId,
            "prove-" + eventId),
        Optional.of(Instant.now()), "access", 2L);
  }

  private void deliver(InboxMessage message) {
    routes.find(message.type()).orElseThrow().deliver(message).await()
        .atMost(WAIT);
  }

  /**
   * WHY: o workflow grava o encerramento antes de terminar, e por isso o motor
   * ainda pode dizer que ele roda quando a execução já aparece encerrada.
   */
  private WorkflowExecutionStatus statusOf(RunId run) {
    return polled(
        () -> client.newUntypedWorkflowStub(run.value()).describe()
            .getStatus(),
        status -> status != WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
        WAIT);
  }

  @Test
  void cancelsTheOpenRunsOfTheDeletedWorkspace() {
    RunId run = new RunId(UUID.randomUUID().toString());
    start.deliver(FlociRuns.start(run.value())).await().atMost(WAIT);
    waitFor(runs, run, found -> !found.activations().isEmpty());
    InboxMessage deleted = deletion(workspace().value(),
        UUID.randomUUID().toString());

    ProcessRun requested = polled(() -> {
      deliver(deleted);
      return runs.find(workspace(), run).await().atMost(WAIT);
    }, found -> found.lifecycle() != Lifecycle.ACTIVE, WAIT);
    deliver(command("run.cancel-requested.v1", run.value()));
    ProcessRun closed = waitFor(runs, run, ProcessRun::isClosed);

    assertEquals(Lifecycle.CANCELLING, requested.lifecycle());
    assertEquals(Closing.Cause.CANCELLED,
        closed.closing().orElseThrow().cause());
    assertEquals(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_CANCELED,
        statusOf(run));
    List<String> types = timelineOf(timeline, run);
    assertTrue(types.contains("run.cancel-requested.v1"), types::toString);
  }

  @Test
  void aWorkspaceWithoutRunsLeavesTheQueueWithoutFailing() {
    InboxMessage withoutRuns = deletion("w-floci-" + UUID.randomUUID(),
        UUID.randomUUID().toString());

    assertDoesNotThrow(() -> deliver(withoutRuns));
  }
}
