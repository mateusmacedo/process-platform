package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionReceipt;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.port.out.Incidents;
import io.smallrye.mutiny.Uni;

class RunIncidentsTest {

  private static final IncidentId INCIDENT = new IncidentId("incident-1");
  private static final ActivationId TOKEN = new ActivationId("token-1");
  private static final ResolutionRequest RETRY = new ResolutionRequest(
      ResolutionKind.RETRY, Optional.empty(), Map.of(), Optional.empty(),
      Optional.empty());
  private static final Resolution RESOLUTION = new Resolution(INCIDENT, TOKEN,
      RETRY);
  private static final CommandContext DELIVERY = context(Actor.system(),
      "evt-resolution");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final RequestResolution requestResolution = new RequestResolution(
      grants, runs, CLOCK, ResolutionFieldCheckTest.HIDES_THE_RULE,
      new FieldChecks(new FakeFieldChecker(), Duration.ofMillis(200)),
      new FakeCheckReports());
  private final DeliverResolution deliverResolution = new DeliverResolution(
      runs, timeline, engine, CLOCK);
  private final ReportCapacityExpiry reportCapacityExpiry = new ReportCapacityExpiry(
      runs, engine);

  @BeforeEach
  void storeTheRunWithAnIncidentAndAllowTheManager() {
    runs.put(WORKSPACE, withIncident());
    grants.allow(WORKSPACE, RunPermission.MANAGE);
  }

  private static ProcessRun withIncident() {
    return activeRun()
        .project(new IncidentOpened(INCIDENT, TOKEN, "n-ok", "Aprovar",
            Incident.Cause.TASK_EXPIRED, Optional.empty(),
            Optional.of(simpleForm())), bySystem("evt-expired"))
        .state();
  }

  private static RequestResolution.Command request(ResolutionRequest asked) {
    return new RequestResolution.Command(new RunTarget(WORKSPACE, RUN),
        INCIDENT, asked, new CommandRequest(new IdempotencyKey("k-resolve"),
            "hash-k-resolve", "corr-1"));
  }

  private ResolutionVerdict deliver() {
    return await(deliverResolution.execute(new DeliverResolution.Command(
        WORKSPACE, RUN, RESOLUTION, DELIVERY)));
  }

  @Test
  void recordsTheResolutionOfAPersonAndAnswersTheReceipt() {
    ResolutionReceipt receipt = await(requestResolution.execute(
        request(RETRY)));

    assertEquals(new ResolutionReceipt(INCIDENT, ResolutionKind.RETRY, NOW),
        receipt);
    assertEquals(Incident.State.RESOLVED, runs.get(WORKSPACE, RUN)
        .incident(INCIDENT).orElseThrow().state());
    assertEquals("run.incident-resolution-requested.v1",
        runs.facts().get(0).type());
  }

  @Test
  void aResolutionWithoutTheManagePermissionIsForbidden() {
    grants.allow(WORKSPACE, RunPermission.READ);

    assertFails(Code.FORBIDDEN, requestResolution.execute(request(RETRY)));
  }

  @Test
  void listsTheOpenIncidentsWithTheReadPermission() {
    Incident incident = withIncident().incident(INCIDENT).orElseThrow();
    ListedIncident listed = new ListedIncident(RUN,
        withIncident().card(), withIncident().board(),
        withIncident().process(), Optional.of("Compras"), incident);
    Incidents incidents = (workspace, cursor, limit) -> Uni
        .createFrom().item(new Incidents.Page(
            workspace.equals(WORKSPACE) && cursor == null
                && limit == ListIncidents.PAGE_SIZE
                    ? List.of(listed)
                    : List.of(),
            "next"));
    ListIncidents list = new ListIncidents(grants, incidents);
    grants.allow(WORKSPACE, RunPermission.READ);

    Incidents.Page page = await(list.execute(
        new ListIncidents.Command(WORKSPACE, null)));

    assertEquals(List.of(listed), page.incidents());
    assertEquals("next", page.nextCursor());
  }

  @Test
  void theListNeedsTheReadPermission() {
    ListIncidents list = new ListIncidents(grants,
        (workspace, cursor, limit) -> Uni.createFrom()
            .item(new Incidents.Page(List.of(), null)));
    grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN,
        list.execute(new ListIncidents.Command(WORKSPACE, null)));
  }

  @Test
  void deliversTheResolutionToTheEngine() {
    ResolutionVerdict verdict = deliver();

    assertEquals(new ResolutionVerdict.Accepted(), verdict);
    assertEquals(List.of("resolve r-1 incident-1 retry evt-resolution"),
        engine.calls());
    assertEquals(List.of(), runs.facts());
  }

  @Test
  void recordsTheRefusalOfTheEngineAndOpensTheIncidentAgain() {
    await(requestResolution.execute(request(RETRY)));
    ResolutionVerdict.Rejected paused = new ResolutionVerdict.Rejected(
        ResolutionVerdict.Rejected.Reason.RUN_PAUSED, Optional.empty());
    engine.answerResolutions(paused);

    assertEquals(paused, deliver());

    assertEquals(Incident.State.OPEN, runs.get(WORKSPACE, RUN)
        .incident(INCIDENT).orElseThrow().state());
    assertEquals(new RunFact.IncidentResolutionRejected(
        occurrence("system", "evt-resolution"), "incident-1", "run_paused",
        Optional.empty()), runs.facts().get(1));
  }

  @Test
  void aResolutionForAClosedRunIsRejectedWithoutTheEngine() {
    closeTheRun();

    ResolutionVerdict verdict = deliver();

    assertEquals(new ResolutionVerdict.Rejected(
        ResolutionVerdict.Rejected.Reason.RUN_CLOSED, Optional.empty()),
        verdict);
    assertEquals(List.of(), engine.calls());
    assertEquals("run.incident-resolution-rejected.v1",
        runs.facts().get(runs.facts().size() - 1).type());
  }

  @Test
  void aResolutionAlreadyHandledBeforeTheEndRecordsNothingAgain() {
    closeTheRun();
    timeline.append(WORKSPACE, RUN, new TimelineEntry("e-1",
        "run.incident-resolved.v1", "system", NOW, "corr-1",
        "evt-resolution", "{}"));
    int before = runs.facts().size();

    deliver();

    assertEquals(before, runs.facts().size());
  }

  @Test
  void takesTheExpiryOfTheCapacityWaitToTheEngineOnlyWhileTheMilestoneWaits() {
    CapacityExpiry expiry = new CapacityExpiry("approved", "col-1");
    ReportCapacityExpiry.Command command = new ReportCapacityExpiry.Command(
        WORKSPACE, RUN, expiry, context(Actor.system(), "evt-expired"));

    assertEquals(false, await(reportCapacityExpiry.execute(command)));
    runs.put(WORKSPACE, activeRun()
        .project(new MilestoneReached(new ActivationId("milestone-1"), "n",
            "N", "approved"), bySystem("evt-step"))
        .state());
    assertTrue(await(reportCapacityExpiry.execute(command)));

    assertEquals(List.of("capacity-expired r-1 approved evt-expired"),
        engine.calls());
  }

  private void closeTheRun() {
    ProcessRun closed = runs.get(WORKSPACE, RUN)
        .reconcile(new EngineState.Closed(Closing.Cause.CANCELLED,
            Optional.empty(), Optional.empty()), bySystem("evt-closed"))
        .state();
    runs.put(WORKSPACE, closed);
  }
}
