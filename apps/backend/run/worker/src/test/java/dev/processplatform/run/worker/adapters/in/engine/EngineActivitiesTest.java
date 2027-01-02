package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.run.worker.CapturedLog;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.temporal.failure.ApplicationFailure;
import dev.processplatform.run.core.application.service.InMemoryAppliedDeliveries;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.application.service.FindAppliedDelivery;
import dev.processplatform.run.core.application.service.ArchiveAppliedDeliveries;
import dev.processplatform.run.core.application.service.DeletedWorkspaces;
import dev.processplatform.run.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.run.core.application.service.StubWorkspaceStatus;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.run.core.application.service.ApplyEngineResult;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages;
import dev.processplatform.run.core.application.service.InMemoryMessageDestinations;
import dev.processplatform.run.core.application.service.InMemoryRetainedMessages;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.ProjectRunEffects;
import dev.processplatform.run.core.application.service.RecordChildRun;
import dev.processplatform.run.core.application.service.RejectAdHocActivity;
import dev.processplatform.run.core.application.service.RejectDecision;
import dev.processplatform.run.core.application.service.RejectMessage;
import dev.processplatform.run.core.application.service.RejectResolution;
import dev.processplatform.run.core.application.service.RejectSignal;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CandidateGap;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.OptionView;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import dev.processplatform.run.worker.adapters.out.rest.AccessApi;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences.Reference;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import dev.processplatform.run.worker.adapters.out.rest.FakeAccess;
import dev.processplatform.run.worker.adapters.out.rest.FakeProcess;
import dev.processplatform.run.worker.adapters.out.rest.ProcessApi;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;

class EngineActivitiesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  // NOTE: sem trace em andamento, o cliente não chega a usar o Vert.x.
  private static final Vertx UNTRACED = null;
  private static final RunId RUN = new RunId("r-1");
  private static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

  private final FakeProcess process = new FakeProcess();
  private final FakeAccess access = new FakeAccess();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final InMemoryAppliedDeliveries archive = new InMemoryAppliedDeliveries();
  private final EngineActivities activities = new EngineActivities(
      new ProcessApi(process, UNTRACED), new ProjectRunEffects(runs, CLOCK),
      new ApplyEngineResult(runs, CLOCK),
      new EngineRejections(new RejectDecision(runs, CLOCK),
          new RejectSignal(runs, CLOCK), new RejectMessage(runs, CLOCK),
          new RejectResolution(runs, CLOCK),
          new RejectAdHocActivity(runs, CLOCK)),
      new RecordChildRun(runs, new ProcessApi(process, UNTRACED), CLOCK,
          new DeletedWorkspaces(closures, status)),
      new RunDeliveries(
          new RetainedDeliveries(new DeliverRetainedMessages(retained,
              new InMemoryMessageDestinations(),
              (run, message) -> Uni.createFrom()
                  .item(new MessageVerdict.Accepted(List.of())),
              new CelExpressionEngine(), CLOCK)),
          new ArchiveAppliedDeliveries(archive),
          new FindAppliedDelivery(archive)),
      new CandidateLookups(new AccessApi(access, UNTRACED),
          new AccessWaits(CLOCK)));

  private void publish(String processId, int number, Graph graph) {
    process.publish("w-1", processId, FakeProcess.version(number, true,
        GraphDocument.newDocument(graph)));
  }

  private ProcessRun started() {
    return startedWith(List.of());
  }

  private ProcessRun startedWith(List<String> milestones) {
    ProcessRun run = ProcessRun.start(
        new StartRequest(WORKSPACE, RUN, new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), PROCESS,
            milestones, Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-start"), CLOCK.instant()))
        .state();
    runs.put(WORKSPACE, run);
    return run;
  }

  private static FormView form() {
    return new FormView("approval", "choose",
        List.of(new OptionView("approved", "Aprovado")),
        List.of(new ExceptionView("x", "Desistir", true)),
        List.of(new FieldView("f", "", "choice", true, List.of("A", "B"),
            null, null, null, null, null)),
        Map.of("f", "A"), null, null);
  }

  @Test
  void recordsTheChildRunWithTheMotherAndTheNameOfTheCalledProcess() {
    ProcessRun mother = started();
    publish("p-pay", 3, around(node("pagar", NodeKind.TASK)));
    ChildRecord recorded = new ChildRecord("w-1", "r-1", "token-4",
        "r-1.token-4", "p-pay", 3, "r-1.token-4/recorded", "corr-1");

    activities.recordChild(recorded);
    activities.recordChild(recorded);

    ProcessRun child = runs.get(WORKSPACE, new RunId("r-1.token-4"));
    assertEquals(Optional.of(new ParentRun(RUN,
        new ActivationId("token-4"))), child.parent());
    assertEquals(mother.card(), child.card());
    assertEquals(new ProcessRef("p-pay", 3), child.process());
    assertEquals(Optional.of("Compras"), child.processName());
    assertEquals(List.of(), child.milestones());
    assertEquals(Lifecycle.ACTIVE, child.lifecycle());
    assertEquals(2, runs.all(WORKSPACE).size());
  }

  @Test
  void loadsTheVersionAndTheVersionsItsSubprocessesCallAtEveryLevel() {
    Graph inner = around(node("deep", NodeKind.SUBPROCESS)
        .with(NodeField.CALLED, new CalledProcess("p-deep", "Fundo", 1)));
    publish("p-buy", 2, graph(
        List.of(node("s", NodeKind.START),
            node("sp", NodeKind.SUBPROCESS).with(NodeField.CALLED,
                new CalledProcess("p-sub", "Sub", 1)),
            node("gone", NodeKind.SUBPROCESS).with(NodeField.CALLED,
                new CalledProcess("p-gone", "Sumiu", 1))),
        List.of()));
    publish("p-sub", 1, inner);

    VersionDocuments documents = activities
        .loadVersions(new VersionRequest("w-1", "p-buy", 2, "r-1",
            "corr-1"));

    assertEquals(List.of("w-1/p-buy/2", "w-1/p-sub/1", "w-1/p-gone/1",
        "w-1/p-deep/1"), process.reads());
    assertEquals(Collections.nCopies(4, "corr-1"), process.requestIds());
    assertEquals(1, documents.called().size());
    assertEquals("p-sub", documents.called().get(0).processId());
    assertEquals(GraphDocument.newDocument(inner).toString(),
        documents.called().get(0).document());
    assertNull(documents.semantics());
  }

  @Test
  void loadsTheSemanticsTheVersionWasPublishedWith() {
    process.publish("w-1", "p-buy", FakeProcess.version(2, true,
        GraphDocument.newDocument(around(task("t"))), 2));

    VersionDocuments documents = activities
        .loadVersions(new VersionRequest("w-1", "p-buy", 2, "r-1",
            "corr-1"));

    assertEquals(2, documents.semantics());
  }

  @Test
  void readsTheConnectionOfTheActivityAndAnswersAMissingOne() {
    ConnectionDocument erp = new ConnectionDocument("c-erp", "ERP", "http",
        "https://erp.example.com", 5, "Idempotency-Key", "Authorization",
        true, 60, List.of());
    process.connect("w-1", erp);

    assertEquals(erp,
        activities.loadConnection(new ConnectionRequest("w-1", "c-erp",
            "r-1", "corr-1")));
    assertNull(activities.loadConnection(new ConnectionRequest("w-1",
        "c-gone", null, null)));
    assertEquals(Arrays.asList("corr-1", null), process.requestIds());
  }

  @Test
  void asksTheDirectoryWhoTheCandidatesAre() {
    Reference manager = new Reference("position", List.of("Gestor"), "p-1");
    Resolution boss = new Resolution("person", List.of("p-boss"), null);
    access.answer(boss);

    DirectoryResolutions found = activities.resolveCandidates(
        new DirectoryLookup("w-1", "r-1", "corr-1", List.of(manager)));

    assertEquals(List.of(boss), found.resolutions());
    assertEquals(
        List.of(new FakeAccess.Asked("w-1",
            new DirectoryReferences(List.of(manager)), "corr-1")),
        access.asked());
  }

  @Test
  void projectsWhatTheCandidatesLacked() {
    started();

    activities.project(new Projection("w-1", "r-1", List.of(
        new EffectView.CandidatesUnresolved("token-1", "h", "Conferir",
            List.of(new EffectView.CandidateGapView(2, "position",
                "no_member")))),
        "evt-1", "corr-1", null));

    RunFact.CandidatesUnresolved fact = assertInstanceOf(
        RunFact.CandidatesUnresolved.class, runs.facts().get(0));
    assertEquals(List.of(new CandidateGap(2, TaskCandidate.Kind.POSITION,
        CandidateGap.Reason.NO_MEMBER)), fact.gaps());
  }

  @Test
  void answersAMissingVersionAndSkipsAnUnreadableOne() {
    process.publish("w-1", "p-bad", FakeProcess.version(1, true,
        new ObjectMapper().createObjectNode().put("version", 1)));

    assertNull(activities.loadVersions(new VersionRequest("w-1", "p-x", 1,
        "r-1", "corr-1"))
        .main());
    assertTrue(activities.loadVersions(new VersionRequest("w-1", "p-bad", 1,
        "r-1", "corr-1"))
        .called().isEmpty());
  }

  @Test
  void projectsTheStepsWithTheCauseAsTheKeyAndTheSystemAsTheAuthor() {
    started();
    Projection projection = new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null),
            new EffectView.MilestoneReached("milestone-1", "ok", "Aprovar",
                "Em análise"),
            new EffectView.MilestoneSettled("milestone-1", "Em análise",
                "refused", "col-1", "column_removed"),
            new EffectView.DecisionTaken(null, "d", "Decidir", List.of("y"))),
        "evt-1", "corr-1", null);

    activities.project(projection);
    activities.project(projection);

    ProcessRun run = runs.get(WORKSPACE, RUN);
    assertEquals(1, run.activations().size());
    assertEquals("evt-1", runs.contexts().get(0).key().value());
    assertEquals(Actor.system(), runs.contexts().get(0).actor());
    assertEquals(1, runs.contexts().size());
    RunFact.TaskDispatched dispatched = assertInstanceOf(
        RunFact.TaskDispatched.class, runs.facts().get(0));
    assertEquals(new TaskForm(TaskForm.StepKind.APPROVAL,
        TaskForm.Resolution.CHOOSE,
        List.of(new TaskForm.Option("approved", "Aprovado")),
        List.of(new TaskForm.ExceptionOption("x", "Desistir", true)),
        List.of(new TaskForm.FormField("f", "", TaskForm.FieldType.CHOICE,
            true, List.of("A", "B"))),
        Map.of("f", "A")),
        dispatched.form());
  }

  @Test
  void aFormWithoutTheInitialValuesStartsEmpty() {
    FormView old = new FormView("task", "complete", List.of(), List.of(),
        List.of(), null, null, null);

    assertEquals(Map.of(), old.initialValues());
  }

  @Test
  void keepsTheStateOfEachStepThatCameWithTheEffects() {
    started();
    Map<String, String> states = new LinkedHashMap<>();
    states.put("start", "done");
    states.put("ok", "active");
    states.put("sub/join", "waiting");

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null)),
        "evt-1", "corr-1",
        new StepStatesView(states, List.of("start:out"),
            Map.of("start", new StepStatesView.StepDataView(
                Map.of("valor", 500.0), "Baixo", null, Map.of())),
            Map.of("loop", new StepStatesView.ProgressView(2, 3)))));

    Map<String, StepStates.State> kept = new LinkedHashMap<>();
    kept.put("start", StepStates.State.DONE);
    kept.put("ok", StepStates.State.ACTIVE);
    kept.put("sub/join", StepStates.State.WAITING);
    Map<String, StepStates.StepData> data = Map.of("start",
        new StepStates.StepData(Map.of("valor", 500.0), Optional.of("Baixo"),
            Optional.empty(), Map.of()));
    assertEquals(
        Optional.of(new StepStates(kept, List.of("start:out"), data,
            Map.of("loop", new StepStates.Progress(2, 3)))),
        runs.get(WORKSPACE, RUN).steps());
  }

  @Test
  void keepsTheObjectAndTheListAnEventBroughtToTheRun() {
    started();
    Map<String, Object> payment = Map.of("pagamento.numero", 8.0,
        "pagamento.cliente",
        Map.of("nome", "Ana", "endereco", Map.of("cidade", "Recife")),
        "pagamento.itens", List.of(Map.of("sku", "a", "notas", List.of("n"))));

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null)),
        "evt-1",
        "corr-1",
        new StepStatesView(Map.of("payment", "done"), List.of(),
            Map.of("payment",
                new StepStatesView.StepDataView(payment, null, null,
                    Map.of())),
            Map.of())));

    StepStates kept = runs.get(WORKSPACE, RUN).steps().orElseThrow();
    assertEquals(payment, kept.data().get("payment").values());
  }

  @Test
  void projectsTheChildThatStartsAndThatCloses() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.ChildStarted("token-1", "sp", "Pagar",
            "r-1.token-1", "p-pay", 3)),
        "evt-1", "corr-1", null));
    Activation waiting = runs.get(WORKSPACE, RUN).activations().get(0);
    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.ChildClosed("token-1", "r-1.token-1",
            "failed")),
        "evt-2", "corr-1", null));

    assertEquals(Activation.Waiting.CHILD, waiting.waiting());
    assertEquals(Optional.of(new RunId("r-1.token-1")), waiting.childRun());
    assertEquals(List.of(), runs.get(WORKSPACE, RUN).activations());
    List<RunFact> facts = runs.facts();
    assertEquals(new RunFact.ChildClosed(facts.get(1).occurrence(),
        "token-1", "r-1.token-1", "failed"), facts.get(1));
  }

  @Test
  void theStateOfEachStepFromAWorkflowBeforeTheDataHasNoData() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null)),
        "evt-1", "corr-1",
        new StepStatesView(Map.of("ok", "active"), List.of(), null, null)));

    assertEquals(Map.of(),
        runs.get(WORKSPACE, RUN).steps().orElseThrow().data());
    assertEquals(Map.of(),
        runs.get(WORKSPACE, RUN).steps().orElseThrow().progress());
  }

  @Test
  void aProjectionWithoutTheStateOfEachStepLeavesItAbsent() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null)),
        "evt-1", "corr-1", null));

    assertEquals(Optional.empty(), runs.get(WORKSPACE, RUN).steps());
  }

  @Test
  void refusesAStepStateItDoesNotKnow() {
    started();
    Projection unknown = new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null)),
        "evt-1", "corr-1",
        new StepStatesView(Map.of("ok", "skipped"), List.of(), Map.of(),
            Map.of()));

    assertThrows(IllegalArgumentException.class,
        () -> activities.project(unknown));
  }

  @Test
  void keepsTheRefusalOfTheBoardToTheMilestone() {
    startedWith(List.of("Em análise"));

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.MilestoneReached("milestone-1", "ok",
            "Aprovar", "Em análise"),
            new EffectView.MilestoneSettled("milestone-1", "Em análise",
                "refused", "col-1", "column_removed")),
        "evt-1", "corr-1", null));

    RunFact.MilestoneSettled settled = assertInstanceOf(
        RunFact.MilestoneSettled.class, runs.facts().get(1));
    assertEquals("refused", settled.result());
    assertEquals("col-1", settled.columnId());
    assertEquals(Optional.of("column_removed"), settled.reason());
  }

  @Test
  void withdrawsTheTaskOfAStepThatLeftWithoutTheDecision() {
    started();
    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null)),
        "evt-1", "corr-1", null));

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepWithdrawn("token-2", "ok", "Aprovar",
            "interrupted")),
        "evt-2", "corr-1", null));

    RunFact.TaskWithdrawn withdrawn = assertInstanceOf(
        RunFact.TaskWithdrawn.class, runs.facts().get(1));
    assertEquals("r-1.token-2", withdrawn.taskId());
    assertEquals("interrupted", withdrawn.reason());
    assertTrue(runs.get(WORKSPACE, RUN).activations().isEmpty());
  }

  @Test
  void projectsTheTimerThatWaitsForTheClockWithoutATask() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.TimerStarted("token-2", "wait", "Esperar",
            "2026-12-11T12:00:00Z")),
        "evt-1", "corr-1", null));

    RunFact.TimerStarted timer = assertInstanceOf(RunFact.TimerStarted.class,
        runs.facts().get(0));
    assertEquals("token-2", timer.activationId());
    assertEquals(Activation.Waiting.TIME,
        runs.get(WORKSPACE, RUN).activations().get(0).waiting());
    assertEquals(Optional.of(Instant.parse("2026-12-11T12:00:00Z")),
        runs.get(WORKSPACE, RUN).activations().get(0).dueAt());
  }

  @Test
  void projectsTheWaitForASignalWithItsEventAndDueDateWhenItHasThem() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(
            new EffectView.SignalWaitStarted("token-2", "w", "Esperar",
                "pago", "2026-12-11T12:00:00Z"),
            new EffectView.SignalWaitStarted("token-3", "v", "Aguardar", null,
                null)),
        "evt-1", "corr-1", null));

    List<Activation> waits = runs.get(WORKSPACE, RUN).activations();
    assertEquals(Activation.Waiting.SIGNAL, waits.get(0).waiting());
    assertEquals(Optional.of("pago"), waits.get(0).eventName());
    assertEquals(Optional.of(Instant.parse("2026-12-11T12:00:00Z")),
        waits.get(0).dueAt());
    assertEquals(Optional.empty(), waits.get(1).eventName());
    assertEquals(Optional.empty(), waits.get(1).dueAt());
    assertInstanceOf(RunFact.SignalWaitStarted.class, runs.facts().get(0));
  }

  @Test
  void closesTheRunWithTheOutcomeOrTheFailureThatTheEngineReports() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.Finished("rejected", "Recusado")), "evt-2",
        "corr-1", null));

    ProcessRun run = runs.get(WORKSPACE, RUN);
    assertEquals(Lifecycle.CLOSED, run.lifecycle());
    assertEquals("Recusado",
        run.closing().orElseThrow().outcome().orElseThrow().label());
  }

  @Test
  void appliesThePauseTheResumptionAndTheFailureOfTheEngine() {
    started();

    activities.applyResult(new EngineResult("w-1", "r-1",
        EngineResult.PAUSED, null, null, "r-1/paused-1", "corr-1"));
    Lifecycle paused = runs.get(WORKSPACE, RUN).lifecycle();
    activities.applyResult(new EngineResult("w-1", "r-1",
        EngineResult.RUNNING, null, null, "r-1/running-2", "corr-1"));
    Lifecycle running = runs.get(WORKSPACE, RUN).lifecycle();
    activities.applyResult(new EngineResult("w-1", "r-1",
        EngineResult.CLOSED, EngineResult.FAILED, "Sem grafo.", "r-1/failed",
        "corr-1"));

    assertEquals(Lifecycle.PAUSED, paused);
    assertEquals(Lifecycle.ACTIVE, running);
    assertEquals(Optional.of("Sem grafo."),
        runs.get(WORKSPACE, RUN).closing().orElseThrow().reason());
    EngineResult lost = new EngineResult("w-1", "r-1", "lost", null, null,
        "k", "corr-1");
    assertThrows(IllegalArgumentException.class,
        () -> activities.applyResult(lost));
  }

  @Test
  void recordsTheRejectionOfADecisionTheStepNoLongerWaitedFor() {
    started();

    activities.rejectDecision(new Rejection("w-1", "r-1", "r-1.token-2",
        "step_already_resolved", null, "evt-9", "corr-1"));
    activities.rejectDecision(new Rejection("w-1", "r-1", "r-1.token-3",
        "invalid_decision", "Preencha o campo Valor.", "evt-10", "corr-1"));

    RunFact.DecisionRejected rejected = assertInstanceOf(
        RunFact.DecisionRejected.class, runs.facts().get(0));
    assertEquals("step_already_resolved", rejected.reason());
    assertEquals(Optional.empty(), rejected.message());
    RunFact.DecisionRejected invalid = assertInstanceOf(
        RunFact.DecisionRejected.class, runs.facts().get(1));
    assertEquals(Optional.of("Preencha o campo Valor."), invalid.message());
    Rejection lost = new Rejection("w-1", "r-1", "r-1.token-2", "lost", null,
        "evt-9", "corr-1");
    assertThrows(IllegalArgumentException.class,
        () -> activities.rejectDecision(lost));
  }

  @Test
  void recordsTheSignalThatTheWorkflowRefusedSignedByTheSystem() {
    started();

    activities.rejectSignal(new SignalRejection("w-1", "r-1", "token-2",
        "pago", "k-signal", "activation_not_waiting", "evt-11", "corr-1"));

    RunFact.SignalRejected rejected = assertInstanceOf(
        RunFact.SignalRejected.class, runs.facts().get(0));
    assertEquals("activation_not_waiting", rejected.reason());
    assertEquals("k-signal", rejected.signalId());
    assertEquals("system", rejected.occurrence().actor());
    assertEquals("evt-11", rejected.occurrence().cause());
    SignalRejection lost = new SignalRejection("w-1", "r-1", "token-2",
        "pago", "k-signal", "lost", "evt-12", "corr-1");
    assertThrows(IllegalArgumentException.class,
        () -> activities.rejectSignal(lost));
  }

  @Test
  void recordsTheAdHocRequestThatTheWorkflowRefusedSignedByTheSystem() {
    started();

    activities.rejectAdHoc(new AdHocRejection("w-1", "r-1", "k-open",
        "Ligar para o cliente", null, "run_closed", "evt-13", "corr-1"));
    activities.rejectAdHoc(new AdHocRejection("w-1", "r-1", "k-cancel", null,
        "ad-hoc-1", "activation_not_waiting", "evt-14", "corr-1"));

    RunFact.AdHocActivityRejected opening = assertInstanceOf(
        RunFact.AdHocActivityRejected.class, runs.facts().get(0));
    RunFact.AdHocActivityRejected cancellation = assertInstanceOf(
        RunFact.AdHocActivityRejected.class, runs.facts().get(1));
    assertEquals("k-open", opening.requestId());
    assertEquals("run_closed", opening.reason());
    assertEquals("system", opening.occurrence().actor());
    assertEquals("evt-13", opening.occurrence().cause());
    assertEquals("k-cancel", cancellation.requestId());
    assertEquals("activation_not_waiting", cancellation.reason());
    AdHocRejection lost = new AdHocRejection("w-1", "r-1", "k-open", "Ligar",
        null, "lost", "evt-15", "corr-1");
    assertThrows(IllegalArgumentException.class,
        () -> activities.rejectAdHoc(lost));
  }

  @Test
  void deliversTheRetainedMessageToTheWaitThatOpened() {
    retained.put(new RetainedMessage(WORKSPACE, "pagamento", "m-1", "evt-m-1",
        Optional.of(new RunId("r-9")), Map.of("numero", 7),
        CLOCK.instant().minusSeconds(90), CLOCK.instant().plusSeconds(60)));

    activities.deliverRetained(new RetainedLookup("w-1", "r-1", "corr-1",
        List.of(new RetainedWait("token-1", "pagamento", List.of(), null,
            false))));

    assertEquals(List.of(), retained.all());
  }

  @Test
  void recordsTheMessageThatTheWorkflowRefusedSignedByTheSystem() {
    started();

    activities.rejectMessage(new MessageRejection("w-1", "r-1", "token-2",
        "pagamento", "m-1", "run_closed", "evt-15", "corr-1"));

    RunFact.MessageRejected rejected = assertInstanceOf(
        RunFact.MessageRejected.class, runs.facts().get(0));
    assertEquals("run_closed", rejected.reason());
    assertEquals("pagamento", rejected.messageName());
    assertEquals("m-1", rejected.messageId());
    assertEquals("system", rejected.occurrence().actor());
    assertEquals("evt-15", rejected.occurrence().cause());
    MessageRejection lost = new MessageRejection("w-1", "r-1", "token-2",
        "pagamento", "m-1", "lost", "evt-16", "corr-1");
    assertThrows(IllegalArgumentException.class,
        () -> activities.rejectMessage(lost));
  }

  @Test
  void projectsTheMessagesAndWhoAwaitsEachOne() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(
            new EffectView.MessageWaitStarted("token-1", "esperar",
                "Esperar", List.of("pagamento"), "2026-12-11T12:00:00Z"),
            new EffectView.MessageSent("reg", "Registrar", "aviso",
                Map.of("motivo", "chuva")),
            new EffectView.MessageCaught("reg", "Registrar", "x",
                "Cancelado", "cancelamento", true),
            new EffectView.ActivityCancelled("token-2", "reg", "Registrar",
                "Requisição HTTP", "cancelamento", "x", "Cancelado",
                "message"),
            new EffectView.MessageListeners(List.of(
                new EffectView.MessageListenerView("esperar", "Esperar",
                    "token-1", "pagamento", null),
                new EffectView.MessageListenerView("reg", "Registrar",
                    "token-3", "cancelamento",
                    new EffectView.ExceptionView("x", "Cancelado", true))))),
        "evt-1", "corr-1", null));

    ProcessRun run = runs.get(WORKSPACE, RUN);
    assertEquals(List.of("run.message-wait-started.v1", "run.message-sent.v1",
        "run.message-caught.v1", "run.activity-cancelled.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertEquals(Optional.of(Instant.parse("2026-12-11T12:00:00Z")),
        run.activation(new ActivationId("token-1")).orElseThrow().dueAt());
    assertEquals(
        List.of(
            new MessageListener(
                new MessageSubscription("esperar", "token-1", "pagamento"),
                "Esperar", Optional.empty()),
            new MessageListener(
                new MessageSubscription("reg", "token-3", "cancelamento"),
                "Registrar", Optional.of(
                    new TaskForm.ExceptionOption("x", "Cancelado", true)))),
        run.messages().current());
  }

  @Test
  void projectsTheIncidentItsResolutionAndItsWithdrawal() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.StepOpened("token-2", "ok", "Aprovar", form(),
            null, null),
            new EffectView.StepWithdrawn("token-2", "ok", "Aprovar",
                "expired"),
            new EffectView.IncidentOpened("token-2", "incident-1", "ok",
                "Aprovar", "task-expired", null, form(), null),
            new EffectView.MilestoneReached("milestone-1", "m", "Marcar",
                "Em análise"),
            new EffectView.IncidentOpened("milestone-1", "incident-2", "m",
                "Marcar", "capacity-expired", "Em análise", null, null)),
        "evt-1", "corr-1", null));
    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.IncidentResolved("token-2", "incident-1",
            "retry"),
            new EffectView.IncidentWithdrawn("milestone-1", "incident-2",
                "path_ended")),
        "evt-2", "corr-1", null));

    ProcessRun run = runs.get(WORKSPACE, RUN);
    assertEquals(List.of("incident-2"), run.incidents().stream()
        .map(found -> found.id().value()).toList());
    assertEquals(
        dev.processplatform.run.core.domain.model.Incident.State.CLOSED,
        run.incidents().get(0).state());
    assertEquals(List.of("task.dispatched.v1", "task.withdrawn.v1",
        "run.incident-opened.v1", "run.incident-opened.v1",
        "run.incident-resolved.v1", "run.incident-withdrawn.v1"),
        runs.facts().stream().map(RunFact::type)
            .filter(type -> !type.equals("card.milestone-requested.v1"))
            .toList());
  }

  @Test
  void projectsTheActivityItsEndAndTheIncidentWithTheDetailOfTheWorker() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.ActivityStarted("token-2", "reg", "Registrar",
            "http.request.v1", "Requisição HTTP", "ERP", "w-1/r-1/token-2/1"),
            new EffectView.ActivityStarted("token-3", "send", "Avisar",
                "email.send.v1", "Envio de e-mail", "SES",
                "w-1/r-1/token-3/1")),
        "evt-1", "corr-1", null));
    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.ActivityCompleted("token-2", "HTTP 201"),
            new EffectView.IncidentOpened("token-3", "incident-1", "send",
                "Avisar", "activity-failed", null, form(),
                new EffectView.DetailView("secret_missing",
                    "A conexão não tem o segredo."))),
        "evt-2", "corr-1", null));

    ProcessRun run = runs.get(WORKSPACE, RUN);
    RunFact.ActivityStarted begun = assertInstanceOf(
        RunFact.ActivityStarted.class, runs.facts().get(0));
    RunFact.ActivityCompleted ended = assertInstanceOf(
        RunFact.ActivityCompleted.class, runs.facts().get(2));
    assertEquals("ERP", begun.connectionName());
    assertEquals("w-1/r-1/token-2/1", begun.effectKey());
    assertEquals("Requisição HTTP", ended.activityTitle());
    assertEquals("HTTP 201", ended.summary());
    assertEquals(List.of("token-3"), run.activations().stream()
        .map(found -> found.id().value()).toList());
    assertEquals(
        Optional
            .of(new dev.processplatform.run.core.domain.model.Incident.Detail(
                Optional.of("secret_missing"), "A conexão não tem o segredo.")),
        run.incidents().get(0).detail());
  }

  @Test
  void projectsTheErrorsAndTheUncertainEffectThatAcceptsTheFailure() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(
            new EffectView.ErrorThrown("reg", "Registrar", "NO_STOCK",
                "Sem estoque", "activity"),
            new EffectView.ErrorCaught("reg", "Registrar", "x", "Sem estoque",
                "NO_STOCK", false),
            new EffectView.ErrorPropagated(null, "Falha"),
            new EffectView.IncidentOpened("token-3", "incident-1", "send",
                "Avisar", "uncertain-effect", null, form(),
                new EffectView.DetailView(null, "Sem resposta."), true)),
        "evt-1", "corr-1", null));

    assertEquals(List.of("run.error-thrown.v1", "run.error-caught.v1",
        "run.error-propagated.v1", "run.incident-opened.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertTrue(runs.get(WORKSPACE, RUN).incidents().get(0).acceptsFailure());
  }

  @Test
  void projectsTheEscalations() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(
            new EffectView.EscalationThrown("reg", "Registrar", "LATE",
                "Atraso", "event"),
            new EffectView.EscalationCaught("reg", "Registrar", "x", "Atraso",
                null, false, true),
            new EffectView.EscalationUnresolved("reg", "Registrar", null,
                "Atraso", "child"),
            new EffectView.EscalationPropagated("LATE", "Atraso")),
        "evt-1", "corr-1", null));

    assertEquals(List.of("run.escalation-thrown.v1",
        "run.escalation-caught.v1", "run.escalation-unresolved.v1",
        "run.escalation-propagated.v1"),
        runs.facts().stream().map(RunFact::type).toList());
  }

  @Test
  void projectsTheSignalsAndTheirListening() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(
            new EffectView.SignalThrown("reg", "Registrar", "parada",
                Map.of("motivo", "chuva")),
            new EffectView.SignalCaught("reg", "Registrar", "x", "Parada",
                "parada", false),
            new EffectView.SignalSubscriptions(List.of(
                new SignalSubscription("reg", "token-1", "parada")))),
        "evt-1", "corr-1", null));

    assertEquals(List.of("run.signal-thrown.v1", "run.signal-caught.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertEquals(
        List.of(SignalListener
            .of(new SignalSubscription("reg", "token-1", "parada"))),
        runs.get(WORKSPACE, RUN).listening().current());
  }

  @Test
  void projectsWhoListensToEachSignal() {
    started();

    activities.project(new Projection("w-1", "r-1",
        List.of(new EffectView.SignalListeners(List.of(
            new EffectView.SignalListenerView("esperar", "Esperar", "token-1",
                null, null),
            new EffectView.SignalListenerView("reg", "Registrar", "token-2",
                "parada", new EffectView.ExceptionView("x", "Parada",
                    false))))),
        "evt-1", "corr-1", null));

    assertEquals(
        List.of(
            new SignalListener(
                new SignalSubscription("esperar", "token-1", null), "Esperar",
                Optional.empty()),
            new SignalListener(
                new SignalSubscription("reg", "token-2", "parada"),
                "Registrar", Optional.of(
                    new TaskForm.ExceptionOption("x", "Parada", false)))),
        runs.get(WORKSPACE, RUN).listening().current());
    assertEquals(List.of(), runs.facts());
  }

  @Test
  void recordsTheResolutionThatTheWorkflowRefusedSignedByTheSystem() {
    started();

    activities.rejectResolution(new ResolutionRejection("w-1", "r-1",
        "incident-1", "invalid_resolution", "Preencha a nota.", "evt-13",
        "corr-1"));

    RunFact.IncidentResolutionRejected rejected = assertInstanceOf(
        RunFact.IncidentResolutionRejected.class, runs.facts().get(0));
    assertEquals("invalid_resolution", rejected.reason());
    assertEquals(Optional.of("Preencha a nota."), rejected.message());
    assertEquals("system", rejected.occurrence().actor());
    assertEquals("evt-13", rejected.occurrence().cause());
    ResolutionRejection lost = new ResolutionRejection("w-1", "r-1",
        "incident-1", "lost", null, "evt-14", "corr-1");
    assertThrows(IllegalArgumentException.class,
        () -> activities.rejectResolution(lost));
  }

  @Test
  void refusesTheChildOfADeletedWorkspaceWithoutRetrying() {
    started();
    publish("p-pay", 3, around(node("pagar", NodeKind.TASK)));
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", CLOCK.instant())).await().indefinitely();
    ChildRecord recorded = new ChildRecord("w-1", "r-1", "token-4",
        "r-1.token-4", "p-pay", 3, "r-1.token-4/recorded", "corr-1");

    try (CapturedLog log = CapturedLog.of(EngineActivities.class);
        MeasureLines measures = MeasureLines.capture()) {
      ApplicationFailure failure = assertThrows(ApplicationFailure.class,
          () -> activities.recordChild(recorded));

      assertTrue(failure.isNonRetryable());
      assertNull(runs.get(WORKSPACE, new RunId("r-1.token-4")));
      assertTrue(log.messages().contains(
          "Effect refused: workspace deleted effect=run workspaceId=w-1"),
          log.messages()::toString);
      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
    }
  }
  @Test
  void findsTheDeliveryItArchivedAndNothingElse() {
    AppliedDelivery kept = new AppliedDelivery(AppliedDelivery.Kind.MESSAGE,
        "m-1#token-1", new MessageVerdict.Accepted(List.of("valor")));

    activities.archiveDeliveries(new DeliveryArchiving("w-1", "r-1",
        List.of(kept), "corr-1"));

    assertEquals(kept, activities.findDelivery(new DeliveryLookup("w-1", "r-1",
        AppliedDelivery.Kind.MESSAGE, "m-1#token-1", "corr-1")));
    assertNull(activities.findDelivery(new DeliveryLookup("w-1", "r-1",
        AppliedDelivery.Kind.REQUEST, "m-1#token-1", "corr-1")));
  }

}
