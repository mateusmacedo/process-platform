package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.run.worker.FlociRuns.WAIT;
import static dev.processplatform.run.worker.FlociRuns.waitFor;
import static dev.processplatform.run.worker.FlociRuns.workspace;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.worker.FlociProfile;
import dev.processplatform.run.worker.FlociRuns;
import dev.processplatform.run.worker.adapters.in.queue.StartRequestedRoute;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.temporal.client.WorkflowClient;
import jakarta.inject.Inject;

/**
 * Prova contra o Floci e o Temporal local: a tarefa humana com o menor prazo
 * que o desenho aceita (1 min) vence pelo temporizador do workflow, a etapa
 * segue o caminho de vencimento e a tarefa sai como vencida
 * ({@code task.withdrawn.v1} com o motivo {@code expired}).
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociExpiryTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration UNTIL_EXPIRED = Duration.ofMinutes(3);
  private static final String WITHDRAWN = "task.withdrawn.v1";

  @Inject
  StartRequestedRoute start;

  @Inject
  Runs runs;

  @Inject
  RunTimeline timeline;

  @Inject
  WorkflowClient client;

  private static boolean waitsAt(ProcessRun run, String step) {
    return run.activations().stream().map(Activation::step).toList()
        .equals(List.of(step));
  }

  private TimelineEntry withdrawal(RunId run) {
    for (TimelineEntry entry : timeline
        .list(workspace(), new RunTimeline.Listing(run, null, 50)).await()
        .atMost(WAIT).entries()) {
      if (WITHDRAWN.equals(entry.type())) {
        return entry;
      }
    }
    return null;
  }

  @Test
  void theTaskWithAShortDueDateExpiresAndTheStepFollowsTheExpiredPath()
      throws IOException {
    String runId = UUID.randomUUID().toString();
    RunId run = new RunId(runId);
    try {
      start.deliver(FlociRuns.expiringStart(runId)).await().atMost(WAIT);
      ProcessRun opened = waitFor(runs, run, found -> waitsAt(found, "check"));

      ProcessRun expired = waitFor(runs, run, found -> waitsAt(found, "late"),
          UNTIL_EXPIRED);

      assertNotNull(opened);
      assertNotNull(expired, "a etapa não venceu a tempo");
      TimelineEntry withdrawn = withdrawal(run);
      assertNotNull(withdrawn);
      JsonNode body = JSON.readTree(withdrawn.body());
      assertEquals("expired", body.get("reason").textValue());
      assertEquals(runId + "." + opened.activations().get(0).id().value(),
          body.get("taskId").textValue());
    } finally {
      client.newUntypedWorkflowStub(runId).terminate("fim do flociTest");
    }
  }
}
