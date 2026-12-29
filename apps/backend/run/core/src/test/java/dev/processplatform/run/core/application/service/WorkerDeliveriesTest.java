package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.ANA;
import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.DecisionVerdict.Rejected;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.DecisionRejected;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.TimelineEntry;

class WorkerDeliveriesTest {

  private static final Decision APPROVE = new Decision(TaskId.of(RUN, TOKEN_1),
      TOKEN_1, "n-approve", Decision.Action.CHOOSE, List.of("x-ok"),
      Map.of("f-note", "ok"), Optional.empty(), Optional.empty(),
      Actor.of(ANA));
  private static final MilestoneResult APPLIED = new MilestoneResult(
      "approved", MilestoneResult.Result.APPLIED, "col-approved",
      Optional.empty());

  private final InMemoryRuns runs = new InMemoryRuns();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final ForwardIntervention forwardIntervention = new ForwardIntervention(
      runs, engine, CLOCK);
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final DeliverDecision deliverDecision = new DeliverDecision(runs,
      timeline, engine, CLOCK);
  private final ConfirmMilestone confirmMilestone = new ConfirmMilestone(runs,
      engine);

  private boolean forward(Kind kind) {
    return await(forwardIntervention
        .execute(new ForwardIntervention.Command(WORKSPACE, RUN, kind,
            context(Actor.of(ANA), "evt-" + kind.name()))));
  }

  private DecisionVerdict deliver() {
    return await(deliverDecision.execute(new DeliverDecision.Command(
        WORKSPACE, RUN, APPROVE, context(Actor.of(ANA), "evt-decided"))));
  }

  @Test
  void forwardsEachRequestTheRunStillAwaits() {
    ProcessRun pausing = activeRun()
        .requestPause(Optional.empty(), byAna("k-pause")).state();
    runs.put(WORKSPACE, pausing);
    boolean paused = forward(Kind.PAUSE);
    runs.put(WORKSPACE, pausing
        .reconcile(new EngineState.Paused(), bySystem("e")).state()
        .requestResumption(Optional.empty(), byAna("k-resume")).state());
    boolean resumed = forward(Kind.RESUME);
    runs.put(WORKSPACE, activeRun()
        .requestCancellation(Optional.empty(), byAna("k-cancel")).state());
    boolean cancelled = forward(Kind.CANCEL);

    assertTrue(paused && resumed && cancelled);
    assertEquals(List.of("pause r-1", "resume r-1", "cancel r-1"),
        engine.calls());
  }

  @Test
  void aCancellationTheEngineNeverHeardOfClosesTheRunAsCancelled() {
    runs.put(WORKSPACE, activeRun().requestCancellation(
        Optional.of("Pedido duplicado"), byAna("k-cancel")).state());
    engine.forgetTheRun();

    boolean cancelled = forward(Kind.CANCEL);
    boolean again = forward(Kind.CANCEL);

    ProcessRun run = runs.get(WORKSPACE, RUN);
    assertTrue(cancelled);
    assertFalse(again);
    assertEquals(Closing.Cause.CANCELLED, run.closing().orElseThrow().cause());
    assertEquals(Optional.of("Pedido duplicado"),
        run.closing().orElseThrow().reason());
    assertEquals(List.of("run.closed.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertEquals("r-1/cancelled-unstarted",
        runs.contexts().get(0).key().value());
    assertEquals(List.of("cancel r-1"), engine.calls());
  }

  @Test
  void aRequestTheEngineAlreadyFulfilledIsNotForwardedAgain() {
    runs.put(WORKSPACE, activeRun());

    assertFalse(forward(Kind.PAUSE));
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void anAcceptedDecisionGoesToTheEngineWithTheEventAsDelivery() {
    runs.put(WORKSPACE, activeRun());

    DecisionVerdict verdict = deliver();

    assertEquals(new DecisionVerdict.Accepted(), verdict);
    assertEquals(List.of("deliver r-1 r-1.token-1 evt-decided"),
        engine.calls());
    assertEquals(0, runs.writes());
  }

  @Test
  void aDecisionTheEngineRejectsIsRecordedForTheTask() {
    runs.put(WORKSPACE, activeRun());
    engine.answer(new Rejected(Rejected.Reason.RUN_PAUSED));

    DecisionVerdict verdict = deliver();

    assertEquals(new Rejected(Rejected.Reason.RUN_PAUSED), verdict);
    assertEquals(List.of(new DecisionRejected(
        occurrence("system", "evt-decided"), "r-1.token-1", "run_paused",
        Optional.empty())), runs.facts());
  }

  @Test
  void aDecisionThatDoesNotFitTheStepIsRecordedWithTheMessage() {
    runs.put(WORKSPACE, activeRun());
    Rejected invalid = new Rejected(Rejected.Reason.INVALID_DECISION,
        Optional.of("Preencha o campo Valor."));
    engine.answer(invalid);

    DecisionVerdict verdict = deliver();

    assertEquals(invalid, verdict);
    assertEquals(List.of(new DecisionRejected(
        occurrence("system", "evt-decided"), "r-1.token-1", "invalid_decision",
        Optional.of("Preencha o campo Valor."))), runs.facts());
  }

  @Test
  void aDecisionOnAClosedRunIsRejectedWithoutTheEngine() {
    runs.put(WORKSPACE, activeRun().reconcile(new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()),
        bySystem("e")).state());

    DecisionVerdict verdict = deliver();

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), verdict);
    assertTrue(engine.calls().isEmpty());
    assertEquals(1, runs.facts().size());
  }

  private ProcessRun closedRun() {
    return activeRun().reconcile(new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()),
        bySystem("e")).state();
  }

  private void recordFact(String eventId, String type, String cause) {
    timeline.append(WORKSPACE, RUN, new TimelineEntry(eventId, type,
        "system", CLOCK.instant(), "corr-1", cause, "{}"));
  }

  @Test
  void aDecisionDeliveredAgainAfterItClosedTheRunRecordsNothing() {
    runs.put(WORKSPACE, closedRun());
    recordFact("f-decided", "run.step-decided.v1", "evt-decided");
    recordFact("f-closed", "run.closed.v1", "evt-decided");

    DecisionVerdict verdict = deliver();

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), verdict);
    assertTrue(engine.calls().isEmpty());
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void findsTheEarlierDeliveryBeyondTheFirstPageOfTheTimeline() {
    runs.put(WORKSPACE, closedRun());
    recordFact("f-decided", "run.step-decided.v1", "evt-decided");
    for (int index = 0; index < HandledDeliveries.PAGE; index++) {
      recordFact("f-" + index, "task.dispatched.v1", "evt-other");
    }

    deliver();

    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void aLateDecisionOnARunWithALongTimelineIsRejectedOnce() {
    runs.put(WORKSPACE, closedRun());
    for (int index = 0; index <= HandledDeliveries.PAGE; index++) {
      recordFact("f-" + index, "task.dispatched.v1", "evt-other");
    }

    deliver();
    recordFact("f-rejected", "run.decision-rejected.v1", "evt-decided");
    deliver();

    assertEquals(List.of(new DecisionRejected(
        occurrence("system", "evt-decided"), "r-1.token-1", "run_closed",
        Optional.empty())), runs.facts());
  }

  @Test
  void confirmsOnlyTheMilestoneAStepStillAwaits() {
    runs.put(WORKSPACE, activeRun().project(new MilestoneReached(TOKEN_2,
        "n-approve", "Aprovar", "approved"), bySystem("e")).state());

    boolean confirmed = await(confirmMilestone
        .execute(new ConfirmMilestone.Command(WORKSPACE, RUN, APPLIED,
            context(Actor.system(), "applied-1"))));
    runs.put(WORKSPACE, activeRun());
    boolean repeated = await(confirmMilestone
        .execute(new ConfirmMilestone.Command(WORKSPACE, RUN, APPLIED,
            context(Actor.system(), "applied-1"))));

    assertTrue(confirmed);
    assertFalse(repeated);
    assertEquals(List.of("milestone r-1 approved applied applied-1"),
        engine.calls());
  }
}
