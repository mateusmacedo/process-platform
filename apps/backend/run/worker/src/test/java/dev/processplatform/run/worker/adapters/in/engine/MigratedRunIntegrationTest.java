package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.engine.TemporalExecutionEngine;
import dev.processplatform.run.worker.adapters.out.engine.TemporalSettings;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;

/**
 * A migração de uma execução parada numa tarefa humana, com o motor real: a
 * antiga termina, a nova começa na v2 com a entrada de retomada, a repetição
 * dos comandos não cria outra execução, e a decisão na nova a leva ao fim.
 */
class MigratedRunIntegrationTest {

  private static final Duration WAIT = Duration.ofSeconds(10);
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");

  private record Settings(String address, String namespace, String taskQueue,
      Duration drainTimeout) implements TemporalSettings {
  }

  @Test
  void aMigratedRunContinuesInTheNewVersionAndTheOldOneStaysTerminated()
      throws Exception {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      rig.activities().version("p-buy", 3, new VersionDocuments(
          WorkflowRig.document(around(task("t"))), List.of(), null));
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun old = run("r-1", 2);
      engine.start(old, context("evt-start"), Optional.empty())
          .await().atMost(WAIT);
      StepOpened opened = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      assertEquals("token-1", opened.activation());

      engine.terminate(old, "migrated", context("evt-migrate")).await()
          .atMost(WAIT);
      ProcessRun migrated = run("r-2", 3);
      ResumeEntry entry = new ResumeEntry("t", "token-1", 2, List.of(),
          Map.of(),
          Map.of(), null, null, null);
      engine.start(migrated, context("evt-migrate"), Optional.of(entry))
          .await().atMost(WAIT);
      engine.start(migrated, context("evt-migrate"), Optional.of(entry))
          .await().atMost(WAIT);
      engine.terminate(old, "migrated", context("evt-migrate")).await()
          .atMost(WAIT);

      StepOpened reopened = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      assertEquals("token-1", reopened.activation());
      assertEquals("t", reopened.step());
      assertEquals(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED,
          status(rig, "r-1"));

      engine.deliver(migrated, complete("r-2", "token-1", "t"),
          new IdempotencyKey("evt-decision")).await().atMost(WAIT);
      rig.client().newUntypedWorkflowStub("r-2")
          .getResult(WAIT.toSeconds(), TimeUnit.SECONDS, Void.class);
      assertEquals(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED,
          status(rig, "r-2"));
    }
  }

  private static TemporalExecutionEngine engineOn(WorkflowRig rig) {
    return new TemporalExecutionEngine(rig.client(),
        new Settings("localhost:7233",
            "test", WorkflowRig.QUEUE, Duration.ofSeconds(5)));
  }

  private static WorkflowExecutionStatus status(WorkflowRig rig, String runId) {
    return rig.client().newUntypedWorkflowStub(runId).describe().getStatus();
  }

  private static CommandContext context(String eventId) {
    return new CommandContext(Actor.system(), new IdempotencyKey(eventId),
        "hash", WorkflowRig.CORRELATION);
  }

  private static ProcessRun run(String id, int version) {
    WorkspaceId workspace = new WorkspaceId(WorkflowRig.WORKSPACE);
    ProcessRef process = new ProcessRef("p-buy", version);
    StartRequest request = new StartRequest(workspace, new RunId(id),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 1),
        process, List.of(), Trigger.COLUMN, Optional.empty());
    return ProcessRun.start(request,
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(workspace, Actor.system(),
            new IdempotencyKey(WorkflowRig.CAUSE), AT))
        .state();
  }

  private static Decision complete(String runId, String activation,
      String step) {
    return new Decision(new TaskId(runId + "." + activation),
        new ActivationId(activation), step, Decision.Action.COMPLETE,
        List.of(), Map.of(), Optional.empty(), Optional.empty(),
        Actor.system());
  }
}
