package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.BINDING;
import static dev.processplatform.run.core.RunSamples.BOARD;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.PROCESS;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/**
 * Uma execução em migração não faz o lote do evento de exclusão falhar antes
 * de as outras serem canceladas: o evento volta a ser entregue depois.
 */
class CancelWorkspaceRunsMigrationTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");

  @Test
  void theOtherRunsAreCancelledAndTheEventIsRetriedAfterTheMigration() {
    InMemoryRuns runs = new InMemoryRuns();
    runs.put(WORKSPACE, runOf("r-1"));
    runs.put(WORKSPACE, migrating("r-2"));
    CancelWorkspaceRuns cancel = new CancelWorkspaceRuns(runs, CLOCK);

    RunError refused = assertThrows(RunError.class, () -> cancel.execute(
        new CancelWorkspaceRuns.Command(WORKSPACE, context("evt-deleted")))
        .await().indefinitely());

    assertEquals(RunError.Code.MIGRATION_IN_PROGRESS, refused.code());
    assertTrue(runs.get(WORKSPACE, new RunId("r-1")).awaits(Kind.CANCEL));
  }

  private static ProcessRun runOf(String id) {
    return ProcessRun.start(request(id), Optional.of(VERSION),
        by("evt-start-" + id)).state();
  }

  private static ProcessRun migrating(String id) {
    ProcessRun paused = runOf(id).reconcile(new EngineState.Paused(),
        by("evt-paused-" + id)).state();
    return paused.requestMigration(by("evt-migrate-" + id), "plan-1").state();
  }

  private static StartRequest request(String id) {
    return new StartRequest(WORKSPACE, new RunId(id), CARD, BOARD, BINDING,
        PROCESS, List.of(), Trigger.COLUMN, Optional.empty());
  }

  private static Authorship by(String key) {
    return new Authorship(WORKSPACE, Actor.of(new PersonId("p-bruno")),
        new IdempotencyKey(key), CLOCK.instant());
  }

  private static CommandContext context(String eventId) {
    return new CommandContext(Actor.of(new PersonId("p-ana")),
        new IdempotencyKey(eventId), "hash-" + eventId, "corr-1");
  }
}
