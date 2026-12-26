package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.adHocForm;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.AdHocVerdict.Rejected;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TimelineEntry;

class RunAdHocActivitiesTest {

  private static final IdempotencyKey REQUEST = new IdempotencyKey("k-adhoc");
  private static final ActivationId AD_HOC = new ActivationId("ad-hoc-1");
  private static final AdHocCommand OPEN = new AdHocCommand.Open(REQUEST,
      "Ligar", Optional.empty(), Optional.empty(),
      new TaskCandidates(List.of()));
  private static final AdHocCommand CANCEL = new AdHocCommand.Cancel(REQUEST,
      AD_HOC);
  private static final CommandContext DELIVERY = context(
      Actor.of(FakeGrants.ANA), "evt-adhoc");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final RequestAdHocActivity requestAdHocActivity = new RequestAdHocActivity(
      grants, runs, CLOCK);
  private final DeliverAdHocActivity deliverAdHocActivity = new DeliverAdHocActivity(
      runs, timeline, engine, CLOCK);

  @BeforeEach
  void storeTheRunWithAnAdHocTaskAndAllowTheManager() {
    runs.put(WORKSPACE, runWithAdHoc());
    grants.allow(WORKSPACE, RunPermission.MANAGE);
  }

  private static ProcessRun runWithAdHoc() {
    return activeRun()
        .project(new StepOpened(AD_HOC, AD_HOC.value(), "Conferir",
            adHocForm(), Optional.empty(), Optional.empty()),
            bySystem("evt-open"))
        .state();
  }

  private static RequestAdHocActivity.Command request(AdHocCommand asked) {
    return new RequestAdHocActivity.Command(new RunTarget(WORKSPACE, RUN),
        asked, new CommandRequest(REQUEST, "hash-k-adhoc", "corr-1"));
  }

  private AdHocVerdict deliver(AdHocCommand asked) {
    return await(deliverAdHocActivity.execute(new DeliverAdHocActivity.Command(
        WORKSPACE, RUN, asked, DELIVERY)));
  }

  private void closeTheRun() {
    runs.put(WORKSPACE, runWithAdHoc().reconcile(new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()),
        bySystem("e")).state());
  }

  @Test
  void recordsTheRequestForTheWorkerAndAnswersWithItsId() {
    IdempotencyKey receipt = await(
        requestAdHocActivity.execute(request(OPEN)));

    assertEquals(REQUEST, receipt);
    assertEquals(List.of(new RunFact.AdHocActivityRequested(
        occurrence("p-ana", "k-adhoc"), "k-adhoc", "Ligar", Optional.empty(),
        Optional.empty(), new TaskCandidates(List.of()))), runs.facts());
  }

  @Test
  void recordsTheCancellationForTheWorker() {
    await(requestAdHocActivity.execute(request(CANCEL)));

    assertEquals(List.of(new RunFact.AdHocActivityCancelRequested(
        occurrence("p-ana", "k-adhoc"), "ad-hoc-1", "k-adhoc")),
        runs.facts());
  }

  @Test
  void withoutThePermissionTheRequestIsRefused() {
    grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN, requestAdHocActivity.execute(request(OPEN)));
    assertEquals(0, runs.writes());
  }

  @Test
  void deliversEachRequestWithItsIdAndTheMessageAsTheCause() {
    assertEquals(new AdHocVerdict.Accepted(), deliver(OPEN));
    assertEquals(new AdHocVerdict.Accepted(), deliver(CANCEL));

    assertEquals(List.of("ad-hoc r-1 open Ligar k-adhoc evt-adhoc",
        "ad-hoc r-1 cancel ad-hoc-1 k-adhoc evt-adhoc"), engine.calls());
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void recordsTheRejectionOfTheEngineSignedByTheSystem() {
    AdHocVerdict refused = new Rejected(
        Rejected.Reason.ACTIVATION_NOT_WAITING);
    engine.answerAdHoc(refused);

    assertEquals(refused, deliver(CANCEL));

    assertEquals(List.of(new RunFact.AdHocActivityRejected(
        occurrence("system", "evt-adhoc"), "k-adhoc", Optional.empty(),
        Optional.of("ad-hoc-1"), "activation_not_waiting")), runs.facts());
    assertEquals(List.of(DELIVERY), runs.contexts());
  }

  @Test
  void aRequestForAClosedRunIsRejectedWithoutTheEngine() {
    closeTheRun();

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), deliver(OPEN));

    assertTrue(engine.calls().isEmpty());
    assertEquals(List.of(new RunFact.AdHocActivityRejected(
        occurrence("system", "evt-adhoc"), "k-adhoc", Optional.of("Ligar"),
        Optional.empty(), "run_closed")), runs.facts());
  }

  @Test
  void aRequestDeliveredAgainAfterTheRunClosedRecordsNothing() {
    closeTheRun();
    timeline.append(WORKSPACE, RUN, new TimelineEntry("f-opened",
        "run.step-opened.v1", "system", CLOCK.instant(), "corr-1",
        "evt-adhoc", "{}"));

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), deliver(OPEN));

    assertTrue(engine.calls().isEmpty());
    assertTrue(runs.facts().isEmpty());
  }
}
