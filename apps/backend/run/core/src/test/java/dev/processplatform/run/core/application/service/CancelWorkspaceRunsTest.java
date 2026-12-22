package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.APPROVED;
import static dev.processplatform.run.core.RunSamples.BINDING;
import static dev.processplatform.run.core.RunSamples.BOARD;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.DELIVERED;
import static dev.processplatform.run.core.RunSamples.PROCESS;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.by;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact.CancellationRequested;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;

class CancelWorkspaceRunsTest {

  private static final String EVENT = "evt-deleted";
  private static final WorkspaceId OTHER = new WorkspaceId("w-2");

  private final InMemoryRuns runs = new InMemoryRuns();
  private final CancelWorkspaceRuns cancelWorkspaceRuns = new CancelWorkspaceRuns(
      runs, CLOCK);

  private static ProcessRun runOf(WorkspaceId workspace, String id) {
    StartRequest request = new StartRequest(workspace, new RunId(id), CARD,
        BOARD, BINDING, PROCESS, List.of(APPROVED, DELIVERED),
        Trigger.COLUMN, Optional.empty());
    return ProcessRun.start(request, Optional.of(VERSION),
        by(Actor.of(new PersonId("p-bruno")), "evt-start-" + id)).state();
  }

  private static CancelWorkspaceRuns.Command deleted(String eventId) {
    CommandContext context = new CommandContext(
        Actor.of(new PersonId("p-ana")), new IdempotencyKey(eventId),
        "hash-" + eventId, "corr-1");
    return new CancelWorkspaceRuns.Command(WORKSPACE, context);
  }

  private void store(ProcessRun run) {
    runs.put(run.workspace(), run);
  }

  private void closeInTheEngine(String id) {
    ProcessRun stored = runs.get(WORKSPACE, new RunId(id));
    EngineState closed = new EngineState.Closed(
        Closing.Cause.CANCELLED,
        Optional.empty(), Optional.empty());
    runs.put(WORKSPACE, stored.reconcile(closed, bySystem("evt-closed"))
        .state());
  }

  @Test
  void aWorkspaceWithoutRunsIsASuccessWithoutEffect() {
    int requested = await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(0, requested);
    assertEquals(0, runs.writes());
  }

  @Test
  void cancelsEveryActiveAndPausedRunOnBehalfOfTheSystem() {
    store(runOf(WORKSPACE, "r-1"));
    store(runOf(WORKSPACE, "r-2"));
    ProcessRun paused = runOf(WORKSPACE, "r-3");
    store(paused.reconcile(new EngineState.Paused(), bySystem("evt-paused"))
        .state());

    int requested = await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(3, requested);
    for (ProcessRun run : runs.all(WORKSPACE)) {
      assertEquals(Lifecycle.CANCELLING, run.lifecycle());
      assertTrue(run.awaits(Kind.CANCEL));
    }
    assertEquals(3, runs.facts().size());
  }

  @Test
  void signsTheFactsAsTheSystemWithTheEventAsTheCause() {
    store(runOf(WORKSPACE, "r-1"));

    await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    CancellationRequested fact = (CancellationRequested) runs.facts().get(0);
    assertEquals("system", fact.occurrence().actor());
    assertEquals(EVENT, fact.occurrence().cause());
    assertEquals(Optional.of(CancelWorkspaceRuns.REASON), fact.reason());
    assertEquals(List.of(new CommandContext(Actor.system(),
        new IdempotencyKey(EVENT + "/r-1"), "hash-" + EVENT, "corr-1")),
        runs.contexts());
  }

  @Test
  void leavesTheRunsOfOtherWorkspacesAlone() {
    store(runOf(OTHER, "r-9"));
    store(runOf(WORKSPACE, "r-1"));

    await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(Lifecycle.ACTIVE,
        runs.get(OTHER, new RunId("r-9")).lifecycle());
  }

  @Test
  void theSameEventTwiceCancelsOnce() {
    store(runOf(WORKSPACE, "r-1"));

    int first = await(cancelWorkspaceRuns.execute(deleted(EVENT)));
    int second = await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(1, first);
    assertEquals(0, second);
    assertEquals(1, runs.writes());
  }

  @Test
  void skipsTheRunsThatAreAlreadyClosedOrCancelling() {
    store(runOf(WORKSPACE, "r-closed"));
    closeInTheEngine("r-closed");
    store(runOf(WORKSPACE, "r-asked"));
    ProcessRun asked = runs.get(WORKSPACE, new RunId("r-asked"));
    store(asked.requestCancellation(Optional.empty(), bySystem("evt-ask"))
        .state());

    int requested = await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(0, requested);
    assertEquals(0, runs.writes());
  }

  @Test
  void aRunClosedBetweenTheListAndTheWriteIsNotAFailure() {
    store(runOf(WORKSPACE, "r-1"));
    runs.interfere(() -> {
      runs.interfere(() -> {
      });
      closeInTheEngine("r-1");
      runs.touch(WORKSPACE, new RunId("r-1"));
    });

    int requested = await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(0, requested);
    assertEquals(Lifecycle.CLOSED, runs.get(WORKSPACE, new RunId("r-1"))
        .lifecycle());
  }

  @Test
  void readsEveryPageOfTheListing() {
    int total = CancelWorkspaceRuns.PAGE_SIZE * 2 + 3;
    for (int index = 0; index < total; index++) {
      store(runOf(WORKSPACE, "r-" + index));
    }

    int requested = await(cancelWorkspaceRuns.execute(deleted(EVENT)));

    assertEquals(total, requested);
    assertTrue(runs.all(WORKSPACE).stream()
        .allMatch(run -> run.lifecycle() == Lifecycle.CANCELLING));
  }

  @Test
  void aWriteFailureFailsTheDeliveryForAnotherAttempt() {
    store(runOf(WORKSPACE, "r-1"));
    runs.interfere(() -> {
      throw RunError.invalidInput("falha do banco");
    });

    assertFails(Code.INVALID_INPUT,
        cancelWorkspaceRuns.execute(deleted(EVENT)));
  }
}
