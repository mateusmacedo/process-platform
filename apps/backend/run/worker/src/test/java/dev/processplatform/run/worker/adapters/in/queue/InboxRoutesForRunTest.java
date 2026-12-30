package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.application.service.ConfirmMilestone;
import dev.processplatform.run.core.application.service.DeliverAdHocActivity;
import dev.processplatform.run.core.application.service.DeliverDecision;
import dev.processplatform.run.core.application.service.DeliverResolution;
import dev.processplatform.run.core.application.service.DeliverSignal;
import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.ForwardIntervention;
import dev.processplatform.run.core.application.service.InMemoryProcessVersions;
import dev.processplatform.run.core.application.service.InMemoryRunTimeline;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.RecordRunStart;
import dev.processplatform.run.core.application.service.ReportCapacityExpiry;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/**
 * As rotas da {@code run-inbox}: cada tipo lê o corpo do esquema e entrega ao
 * caso de uso do {@code run-core}, com o contexto da mensagem.
 */
class InboxRoutesForRunTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryProcessVersions versions = new InMemoryProcessVersions();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();

  private static InboxMessage message(String type, String eventId,
      String actor, ObjectNode body) {
    Actor author = "system".equals(actor)
        ? Actor.system()
        : Actor.of(new PersonId(actor));
    return new InboxMessage(eventId, type, WORKSPACE.value(), body,
        new CommandContext(author, new IdempotencyKey(eventId), "hash-1",
            "corr-1"));
  }

  private static ObjectNode startBody(String runId, int version) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("cardId", "c-1").put("boardId", "b-1").put("bindingKey", "k-buy")
        .put("bindingVersion", 3).put("processId", "p-buy")
        .put("processVersion", version).put("trigger", "column");
    body.putArray("milestones").add("Em análise").add("Em análise");
    return body;
  }

  private StartRequestedRoute startRoute() {
    return new StartRequestedRoute(
        new RecordRunStart(runs, versions, engine, CLOCK,
            NoWorkspaceDeleted.check()));
  }

  private ProcessRun waitingRun() {
    ProcessRun started = ProcessRun.start(
        new StartRequest(WORKSPACE, new RunId("r-1"), new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), PROCESS,
            List.of("Em análise"), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-start"), CLOCK.instant()))
        .state();
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of());
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-step"), CLOCK.instant());
    ProcessRun opened = started
        .project(new InterpreterEffect.StepOpened(
            new ActivationId("token-2"), "t", "Triagem", form,
            Optional.empty(), Optional.empty()), bySystem)
        .state();
    return opened
        .project(new InterpreterEffect.MilestoneReached(
            new ActivationId("milestone-1"), "t", "Triagem", "Em análise"),
            bySystem)
        .state();
  }

  @Test
  void recordsTheStartOnceAndStartsTheEngineOnEachDelivery() {
    versions.publish(WORKSPACE,
        new PublishedVersion(PROCESS, "Compras", true));
    StartRequestedRoute route = startRoute();
    InboxMessage start = message(route.type(), "evt-1", "p-ana",
        startBody("r-1", 2));

    String left = route.deliver(start).await().atMost(WAIT);
    route.deliver(start).await().atMost(WAIT);

    assertEquals("lifecycle=active", left);
    ProcessRun run = runs.get(WORKSPACE, new RunId("r-1"));
    assertEquals(Lifecycle.ACTIVE, run.lifecycle());
    assertEquals(List.of("Em análise"), run.milestones());
    assertEquals(Optional.empty(), run.cardAssignee());
    assertEquals(
        List.of("start r-1 evt-1/opening", "start r-1 evt-1/opening"),
        engine.calls());
  }

  @Test
  void recordsTheCardAssigneeOfTheStartWhenTheCardHasOne() {
    versions.publish(WORKSPACE,
        new PublishedVersion(PROCESS, "Compras", true));
    StartRequestedRoute route = startRoute();

    route.deliver(message(route.type(), "evt-1", "p-ana",
        startBody("r-1", 2).put("cardAssignee", "p-bia"))).await()
        .atMost(WAIT);

    assertEquals(Optional.of(new PersonId("p-bia")),
        runs.get(WORKSPACE, new RunId("r-1")).cardAssignee());
  }

  @Test
  void closesTheRunOfADeactivatedVersionWithoutStartingTheEngine() {
    versions.publish(WORKSPACE,
        new PublishedVersion(PROCESS, "Compras", false));
    StartRequestedRoute route = startRoute();

    String left = route.deliver(message(route.type(), "evt-1", "p-ana",
        startBody("r-1", 2))).await().atMost(WAIT);

    assertEquals("lifecycle=closed", left);
    ProcessRun run = runs.get(WORKSPACE, new RunId("r-1"));
    assertEquals(Lifecycle.CLOSED, run.lifecycle());
    assertEquals(Optional.of("A versão publicada do processo está desativada."),
        run.closing().orElseThrow().reason());
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void refusesAStartWithoutTheFieldsOfTheSchema() {
    StartRequestedRoute route = startRoute();
    ObjectNode wrongTrigger = startBody("r-1", 2).put("trigger", "timer");
    ObjectNode noVersion = startBody("r-1", 2).put("processVersion", "2");
    ObjectNode badMilestones = startBody("r-1", 2).put("milestones", "x");
    ObjectNode blankAssignee = startBody("r-1", 2).put("cardAssignee", " ");

    for (ObjectNode body : List.of(wrongTrigger, noVersion, badMilestones,
        blankAssignee, JSON.createObjectNode())) {
      InboxMessage malformed = message(route.type(), "evt-1", "p-ana", body);
      assertThrows(MalformedMessage.class, () -> route.deliver(malformed));
    }
  }

  @Test
  void deliversTheDecisionToTheEngineWithTheEventAsItsId() {
    runs.put(WORKSPACE, waitingRun());
    TaskDecidedRoute route = new TaskDecidedRoute(
        new DeliverDecision(runs, new InMemoryRunTimeline(), engine,
            CLOCK));
    ObjectNode body = JSON.createObjectNode().put("taskId", "r-1.token-2")
        .put("runId", "r-1").put("activationId", "token-2").put("step", "t")
        .put("action", "choose").put("note", "ok");
    body.putArray("exits").add("yes");
    body.putObject("values").put("n", 3).put("b", true).putNull("x")
        .put("s", "a");
    body.putArray("uncheckedFields").add("s");

    String left = route
        .deliver(message(route.type(), "evt-d", "p-bruno", body)).await()
        .atMost(WAIT);

    assertEquals("delivered=true", left);
    assertEquals(List.of("deliver r-1 r-1.token-2 evt-d [s]"), engine.calls());
  }

  @Test
  void saysWhyTheEngineRefusedWithoutThePhraseOfWhoDecided() {
    runs.put(WORKSPACE, waitingRun());
    InMemoryRunTimeline timeline = new InMemoryRunTimeline();
    engine.answer(new DecisionVerdict.Rejected(
        DecisionVerdict.Rejected.Reason.INVALID_DECISION,
        Optional.of("Preencha a nota.")));
    engine.answerSignals(new SignalVerdict.Rejected(
        SignalVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING));
    engine.answerResolutions(new ResolutionVerdict.Rejected(
        ResolutionVerdict.Rejected.Reason.INVALID_RESOLUTION,
        Optional.of("Preencha a nota.")));
    ObjectNode onStep = JSON.createObjectNode().put("runId", "r-1")
        .put("activationId", "token-2");

    assertEquals("delivered=false reason=invalid_decision", left(
        new TaskDecidedRoute(
            new DeliverDecision(runs, timeline, engine, CLOCK)),
        onStep.deepCopy().put("taskId", "r-1.token-2").put("step", "t")
            .put("action", "complete")));
    assertEquals("delivered=false reason=activation_not_waiting", left(
        new SignalRequestedRoute(
            new DeliverSignal(runs, timeline, engine, CLOCK)),
        onStep.deepCopy().put("eventName", "pago").put("signalId", "k-1")));
    assertEquals("delivered=false reason=invalid_resolution", left(
        new IncidentResolutionRequestedRoute(
            new DeliverResolution(runs, timeline, engine, CLOCK)),
        onStep.deepCopy().put("incidentId", "incident-1")
            .put("kind", "retry")));
  }

  private static String left(InboxRoute route, ObjectNode body) {
    String eventId = "evt-" + route.type();
    return route.deliver(message(route.type(), eventId, "p-ana", body))
        .await().atMost(WAIT);
  }

  @Test
  void deliversTheSignalToTheEngineWithItsIdAndTheEventAsTheCause() {
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-wait"), CLOCK.instant());
    runs.put(WORKSPACE, waitingRun()
        .project(new InterpreterEffect.SignalWaitStarted(
            new ActivationId("token-3"), "w", "Esperar", Optional.of("pago"),
            Optional.empty()), bySystem)
        .state());
    SignalRequestedRoute route = new SignalRequestedRoute(
        new DeliverSignal(runs, new InMemoryRunTimeline(), engine, CLOCK));
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("activationId", "token-3").put("eventName", "pago")
        .put("signalId", "k-signal");

    route.deliver(message(route.type(), "evt-s", "p-bruno", body)).await()
        .atMost(WAIT);

    assertEquals("run.signal-requested.v1", route.type());
    assertEquals(List.of("signal r-1 token-3 pago k-signal evt-s"),
        engine.calls());
  }

  private DeliverAdHocActivity deliverAdHoc() {
    return new DeliverAdHocActivity(runs, new InMemoryRunTimeline(), engine,
        CLOCK);
  }

  private static ObjectNode adHocBody() {
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("requestId", "k-open").put("name", "Ligar para o cliente")
        .put("instructions", "Confirme o endereço.")
        .put("dueAt", "2026-12-28T12:00:00Z");
    body.putArray("candidates").addObject().put("kind", "group")
        .put("id", "g-vendas");
    return body;
  }

  @Test
  void deliversTheAdHocActivityAndItsCancellationToTheEngine() {
    runs.put(WORKSPACE, waitingRun());
    InboxRoute opening = new AdHocActivityRequestedRoute(deliverAdHoc());
    InboxRoute cancellation = new AdHocActivityCancelRequestedRoute(
        deliverAdHoc());
    ObjectNode cancelled = JSON.createObjectNode().put("runId", "r-1")
        .put("requestId", "k-cancel").put("activationId", "ad-hoc-1");

    String opened = left(opening, adHocBody());
    String gone = left(cancellation, cancelled);

    assertEquals("run.ad-hoc-activity-requested.v1", opening.type());
    assertEquals("run.ad-hoc-activity-cancel-requested.v1",
        cancellation.type());
    assertEquals("delivered=true", opened);
    assertEquals("delivered=true", gone);
    assertEquals(List.of(
        "ad-hoc r-1 open Ligar para o cliente k-open evt-" + opening.type(),
        "ad-hoc r-1 cancel ad-hoc-1 k-cancel evt-" + cancellation.type()),
        engine.calls());
  }

  @Test
  void saysWhyTheEngineRefusedTheAdHocActivity() {
    runs.put(WORKSPACE, waitingRun());
    engine.answerAdHoc(new AdHocVerdict.Rejected(
        AdHocVerdict.Rejected.Reason.RUN_PAUSED));

    assertEquals("delivered=false reason=run_paused",
        left(new AdHocActivityRequestedRoute(deliverAdHoc()), adHocBody()));
  }

  @Test
  void refusesAnAdHocActivityWithACandidateOfAnotherKind() {
    AdHocActivityRequestedRoute route = new AdHocActivityRequestedRoute(
        deliverAdHoc());
    ObjectNode body = adHocBody();
    body.putArray("candidates").addObject().put("kind", "card-assignee")
        .put("id", "p-ana");

    InboxMessage malformed = message(route.type(), "evt-1", "p-ana", body);
    assertThrows(MalformedMessage.class, () -> route.deliver(malformed));
  }

  @Test
  void refusesADecisionWithAnUnknownActionOrValue() {
    TaskDecidedRoute route = new TaskDecidedRoute(
        new DeliverDecision(runs, new InMemoryRunTimeline(), engine,
            CLOCK));
    ObjectNode unknown = JSON.createObjectNode().put("taskId", "r-1.t")
        .put("runId", "r-1").put("activationId", "t").put("step", "t")
        .put("action", "skip");
    ObjectNode nested = unknown.deepCopy().put("action", "complete");
    nested.putObject("values").putObject("deep");
    ObjectNode notObject = unknown.deepCopy().put("action", "complete")
        .put("values", "x");
    ObjectNode exitsNotText = unknown.deepCopy().put("action", "choose");
    exitsNotText.putArray("exits").add(1);

    for (ObjectNode body : List.of(unknown, nested, notObject,
        exitsNotText)) {
      InboxMessage malformed = message(route.type(), "evt-d", "p-bruno", body);
      assertThrows(MalformedMessage.class, () -> route.deliver(malformed));
    }
  }

  @Test
  void deliversTheAnswerToTheMilestoneTheRunStillAwaits() {
    runs.put(WORKSPACE, waitingRun());
    MilestoneAppliedRoute route = new MilestoneAppliedRoute(
        new ConfirmMilestone(runs, engine));
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("cardId", "c-1").put("milestone", "Em análise")
        .put("result", "refused").put("columnId", "col-1")
        .put("reason", "column_removed");
    ObjectNode unknown = body.deepCopy().put("result", "maybe");

    String left = route
        .deliver(message(route.type(), "evt-m", "system", body)).await()
        .atMost(WAIT);

    assertEquals("delivered=true milestone=Em análise", left);
    assertEquals(List.of("milestone r-1 Em análise refused evt-m"),
        engine.calls());
    InboxMessage malformed = message(route.type(), "evt-n", "system", unknown);
    assertThrows(MalformedMessage.class, () -> route.deliver(malformed));
  }

  @Test
  void takesTheInterventionsTheRunAwaitsToTheEngine() {
    InterventionRoutes routes = new InterventionRoutes();
    ForwardIntervention forward = new ForwardIntervention(runs, engine, CLOCK);
    InboxRoute cancel = routes.cancelRequested(forward);
    InboxRoute pause = routes.pauseRequested(forward);
    InboxRoute resume = routes.resumeRequested(forward);
    Authorship byAna = new Authorship(WORKSPACE, Actor.of(new PersonId("p-1")),
        new IdempotencyKey("k-1"), CLOCK.instant());
    runs.put(WORKSPACE, waitingRun().requestCancellation(Optional.empty(),
        byAna).state());
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1");

    String cancelled = cancel
        .deliver(message(cancel.type(), "evt-c", "p-1", body)).await()
        .atMost(WAIT);
    String notAwaited = pause
        .deliver(message(pause.type(), "evt-p", "p-1", body)).await()
        .atMost(WAIT);
    resume.deliver(message(resume.type(), "evt-r", "p-1", body)).await()
        .atMost(WAIT);

    assertEquals("delivered=true", cancelled);
    assertEquals("delivered=false", notAwaited);
    assertEquals(List.of("run.cancel-requested.v1", "run.pause-requested.v1",
        "run.resume-requested.v1"),
        List.of(cancel.type(), pause.type(), resume.type()));
    assertEquals(List.of("cancel r-1"), engine.calls());
  }

  @Test
  void deliversTheResolutionOfAnIncidentToTheEngineWithTheEventAsItsId() {
    runs.put(WORKSPACE, waitingRun());
    IncidentResolutionRequestedRoute route = new IncidentResolutionRequestedRoute(
        new DeliverResolution(runs, new InMemoryRunTimeline(), engine,
            CLOCK));
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("incidentId", "incident-1").put("activationId", "token-2")
        .put("kind", "reassign").put("note", "trocar");
    body.putObject("values");
    body.putObject("assignee").put("kind", "role").put("id", "r-1");

    route.deliver(message(route.type(), "evt-r", "p-ana", body)).await()
        .atMost(WAIT);

    assertEquals("run.incident-resolution-requested.v1", route.type());
    assertEquals(List.of("resolve r-1 incident-1 reassign evt-r"),
        engine.calls());
  }

  private List<String> uncheckedDeliveredFor(ObjectNode body) {
    runs.put(WORKSPACE, waitingRun());
    IncidentResolutionRequestedRoute route = new IncidentResolutionRequestedRoute(
        new DeliverResolution(runs, new InMemoryRunTimeline(), engine,
            CLOCK));

    route.deliver(message(route.type(), "evt-r", "p-ana", body)).await()
        .atMost(WAIT);

    assertEquals(1, engine.resolutions().size());
    return engine.resolutions().get(0).uncheckedFields();
  }

  private static ObjectNode confirmation() {
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("incidentId", "incident-1").put("activationId", "token-2")
        .put("kind", "confirm");
    body.putObject("values");
    return body;
  }

  @Test
  void joinsWhatWasNotAnsweredAndWhatTheExceptionPassedWithoutRepeating() {
    ObjectNode body = confirmation();
    body.putArray("notChecked").add("cnpj").add("socios/1/doc");
    ObjectNode override = body.putObject("override");
    override.put("justification", "Conferido no cartório.");
    override.putArray("fields").add("nome").add("socios/1/doc");

    assertEquals(List.of("cnpj", "socios/1/doc", "nome"),
        uncheckedDeliveredFor(body));
  }

  @Test
  void aResolutionWithoutExceptionOrSilenceHasNothingUnchecked() {
    assertEquals(List.of(), uncheckedDeliveredFor(confirmation()));
  }

  @Test
  void refusesAResolutionWithAnUnknownKindOrAssignee() {
    IncidentResolutionRequestedRoute route = new IncidentResolutionRequestedRoute(
        new DeliverResolution(runs, new InMemoryRunTimeline(), engine,
            CLOCK));
    ObjectNode unknown = JSON.createObjectNode().put("runId", "r-1")
        .put("incidentId", "incident-1").put("activationId", "token-2")
        .put("kind", "maybe");
    ObjectNode badAssignee = unknown.deepCopy().put("kind", "reassign");
    badAssignee.putObject("assignee").put("kind", "group").put("id", "g");
    ObjectNode assigneeAsText = unknown.deepCopy().put("kind", "reassign")
        .put("assignee", "r-1");

    for (ObjectNode body : List.of(unknown, badAssignee, assigneeAsText)) {
      InboxMessage malformed = message(route.type(), "evt-x", "p-ana", body);
      assertThrows(MalformedMessage.class, () -> route.deliver(malformed));
    }
  }

  @Test
  void takesTheExpiryOfTheCapacityWaitToTheMilestoneTheRunStillAwaits() {
    runs.put(WORKSPACE, waitingRun());
    CapacityWaitExpiredRoute route = new CapacityWaitExpiredRoute(
        new ReportCapacityExpiry(runs, engine));
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("milestone", "Em análise").put("columnId", "col-1");

    String left = route
        .deliver(message(route.type(), "evt-e", "system", body)).await()
        .atMost(WAIT);

    assertEquals("delivered=true milestone=Em análise", left);
    assertEquals("card.capacity-wait-expired.v1", route.type());
    assertEquals(List.of("capacity-expired r-1 Em análise evt-e"),
        engine.calls());
  }
}
