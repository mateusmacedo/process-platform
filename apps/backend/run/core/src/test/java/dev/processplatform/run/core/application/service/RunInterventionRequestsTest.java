package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact.CancellationRequested;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.model.RunFact.ResumeRequested;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;

class RunInterventionRequestsTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final RequestCancellation requestCancellation = new RequestCancellation(
      grants, runs, CLOCK);
  private final RequestPause requestPause = new RequestPause(grants, runs,
      CLOCK);
  private final RequestResumption requestResumption = new RequestResumption(
      grants, runs, CLOCK);

  @BeforeEach
  void storeTheRunAndAllowTheManager() {
    runs.put(WORKSPACE, activeRun());
    grants.allow(WORKSPACE, RunPermission.MANAGE);
  }

  private static InterventionRequest request(String key,
      Optional<String> reason) {
    return new InterventionRequest(new RunTarget(WORKSPACE, RUN), reason,
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  private void pauseInTheEngine() {
    ProcessRun stored = runs.get(WORKSPACE, RUN);
    runs.put(WORKSPACE, stored
        .reconcile(new EngineState.Paused(), bySystem("evt-paused")).state());
  }

  @Test
  void cancellingRecordsWhoAskedAndWhyForTheWorker() {
    ProcessRun run = await(requestCancellation
        .execute(request("k-cancel", Optional.of("Desistiu"))));

    assertEquals(Lifecycle.CANCELLING, run.lifecycle());
    assertEquals(List.of(new CancellationRequested(
        occurrence("p-ana", "k-cancel"), Optional.of("Desistiu"))),
        runs.facts());
    assertEquals(List.of(new CommandContext(Actor.of(FakeGrants.ANA),
        new IdempotencyKey("k-cancel"), "hash-k-cancel", "corr-1")),
        runs.contexts());
  }

  @Test
  void pausingAndThenResumingRecordsEachRequest() {
    ProcessRun pausing = await(
        requestPause.execute(request("k-pause", Optional.empty())));
    pauseInTheEngine();
    ProcessRun resuming = await(
        requestResumption.execute(request("k-resume", Optional.empty())));

    assertTrue(pausing.awaits(Kind.PAUSE));
    assertTrue(resuming.awaits(Kind.RESUME));
    assertEquals(List.of(
        new PauseRequested(occurrence("p-ana", "k-pause"), Optional.empty()),
        new ResumeRequested(occurrence("p-ana", "k-resume"),
            Optional.empty())),
        runs.facts());
  }

  @Test
  void aRepeatedRequestWritesNothing() {
    await(requestPause.execute(request("k-pause", Optional.empty())));

    ProcessRun again = await(
        requestPause.execute(request("k-again", Optional.empty())));

    assertTrue(again.awaits(Kind.PAUSE));
    assertEquals(1, runs.writes());
  }

  @Test
  void refusesWhatTheLifecycleDoesNotAllow() {
    assertFails(Code.RUN_NOT_PAUSED, requestResumption
        .execute(request("k-resume", Optional.empty())));
    pauseInTheEngine();
    assertFails(Code.RUN_PAUSED,
        requestPause.execute(request("k-pause", Optional.empty())));
    await(requestCancellation.execute(request("k-cancel", Optional.empty())));
    assertFails(Code.RUN_CLOSED,
        requestResumption.execute(request("k-resume", Optional.empty())));
  }

  @Test
  void withoutThePermissionNothingIsRead() {
    grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN,
        requestPause.execute(request("k-pause", Optional.empty())));
    assertEquals(0, runs.writes());
  }

  @Test
  void aRunThatDoesNotExistIsNotFound() {
    InterventionRequest missing = new InterventionRequest(
        new RunTarget(WORKSPACE, new RunId("r-missing")), Optional.empty(),
        new CommandRequest(new IdempotencyKey("k-1"), "hash", "corr-1"));

    assertFails(Code.NOT_FOUND, requestCancellation.execute(missing));
  }

  @Test
  void requestsAgainWhenTheWorkflowWroteTheRunAtTheSameTime() {
    runs.interfere(() -> {
      runs.interfere(() -> {
      });
      runs.touch(WORKSPACE, RUN);
    });

    ProcessRun run = await(
        requestCancellation.execute(request("k-cancel", Optional.empty())));

    assertEquals(Lifecycle.CANCELLING, run.lifecycle());
    assertEquals(2, runs.writes());
  }
}
