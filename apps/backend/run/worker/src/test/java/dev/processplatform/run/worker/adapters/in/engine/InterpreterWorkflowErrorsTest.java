package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildClosed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DetailView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorPropagated;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * Os erros BPMN no workflow (ADR 0043, semântica 4): a falha da atividade
 * que a borda captura, o efeito incerto registrado como falha, o erro sem
 * captura no incidente e o erro da execução filha que sobe para a mãe.
 */
class InterpreterWorkflowErrorsTest {

  private static final String RUN = "r-1";
  private static final String CHILD = "r-1.token-1";
  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());
  private static final String NOT_FOUND = "O destino respondeu 404.";
  private static final String LOST = "A resposta não chegou depois do envio.";
  private static final String REGISTERED = "O efeito da atividade ficou"
      + " incerto e foi registrado como falha.";

  /** O erro da resposta recusada, com o código do conector. */
  private static final Declarations REFUSALS = new Declarations(
      List.of(new ItemDeclaration("falha", ItemDeclaration.Kind.INFORMATION,
          false,
          new ItemDeclaration.Structure(List.of(
              ActivityField.of("code", "Código", ActivityField.Type.TEXT,
                  true),
              ActivityField.of("message", "Mensagem",
                  ActivityField.Type.TEXT, false))),
          List.of(), Map.of())),
      List.of(ErrorGraphs.error("recusa", "Recusada", "http_client_error",
          "falha")),
      List.of());

  /** A requisição "registrar", a tarefa "after" e as bordas dela. */
  private static Graph requesting(Node registrar, Node... boundaries) {
    return ErrorGraphs.guarded(registrar, boundaries)
        .withDeclarations(REFUSALS);
  }

  private static Node caughtBy(String errorId) {
    return ErrorGraphs.catching("recusada", "registrar", errorId);
  }

  private static WorkflowRig rigOf(Graph graph, FakeActivityWorker worker,
      Semantics semantics) {
    WorkflowRig rig = WorkflowRig.withActivityWorker(graph, semantics, worker);
    rig.activities().connection(ERP);
    return rig;
  }

  private static WorkflowRig rigOf(Graph graph, FakeActivityWorker worker) {
    return rigOf(graph, worker, Semantics.CURRENT);
  }

  /** A tarefa "pagar" e o Fim que lança o erro. */
  private static Graph paymentFlow() {
    Node pay = node("pagar", NodeKind.HUMAN_TASK);
    return graph(
        List.of(node("cs", NodeKind.START), pay,
            ErrorGraphs.throwing("x", "estoque")),
        List.of(link("cs", "pagar"), link("pagar", "x")));
  }

  /** A versão chamada, com a declaração do erro que o Fim dela lança. */
  private static Graph failingPayment() {
    return paymentFlow().withDeclarations(ErrorGraphs.declarations());
  }

  private static Node calling() {
    return RunGraphs.subprocess("sp", paymentFlow())
        .with(NodeField.CALLED, CALLED);
  }

  /** A mãe que chama a versão, com a borda "b" no subprocesso. */
  private static Graph catchingMother() {
    return ErrorGraphs.guarded(calling(),
        ErrorGraphs.catching("b", "sp", "estoque"));
  }

  /** A mãe que chama a versão sem capturar o erro dela. */
  private static Graph plainMother() {
    return ErrorGraphs.guarded(calling());
  }

  private static WorkflowRig motherRig(Graph mother) {
    WorkflowRig rig = WorkflowRig.of(mother, Semantics.CURRENT);
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(WorkflowRig.document(failingPayment()),
            List.of(), Semantics.CURRENT.number()));
    return rig;
  }

  private static DecisionInput complete(String runId, StepOpened step) {
    return new DecisionInput("e-" + runId + "-" + step.step(),
        runId + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), Map.of(), null, null);
  }

  private static ResolutionInput resolution(String deliveryId,
      String incident, String activation, String kind) {
    return new ResolutionInput(deliveryId, incident, activation, kind, null,
        Map.of(), null, null, null);
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (type.isInstance(effect)) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("a projeção não tem " + type.getSimpleName()
        + ": " + projection.effects());
  }

  /**
   * NOTE: o histórico deste cenário é o {@code errors} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theBoundaryCatchesTheFailureOfTheActivityAndKeepsItsData() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently("http_client_error", NOT_FOUND);
    Node boundary = ErrorGraphs.capturing(caughtBy("recusa"), "falha");
    try (WorkflowRig rig = rigOf(
        requesting(TestActivities.request("registrar"), boundary), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Projection caught = rig.activities().nextProjection();
      StepOpened recovery = effectOf(StepOpened.class, caught);
      workflow.decide(complete(RUN, recovery));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(RUN + "/activity-ended-token-1", caught.cause());
      assertEquals(List.of(
          new StepWithdrawn("token-1", "registrar", "registrar",
              "interrupted"),
          new ErrorThrown("registrar", "registrar", "http_client_error",
              "http_client_error", "activity"),
          new ErrorCaught("registrar", "registrar", "recusada", "recusada",
              "http_client_error", false),
          recovery, new BoundariesArmed(List.of())), caught.effects());
      assertEquals("r-recusada", recovery.step());
      assertEquals(Map.of("falha.code", "http_client_error",
          "falha.message", NOT_FOUND),
          caught.steps().data().get("recusada").values());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "errors");
    }
  }

  @Test
  void aFailureNoBoundaryCatchesStillStopsTheStepInAnIncident() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently("secret_missing", "Sem segredo.");
    try (WorkflowRig rig = rigOf(requesting(
        TestActivities.request("registrar"), caughtBy("recusa")), worker)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Projection stopped = rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class, stopped);

      assertEquals(List.of(incident), stopped.effects());
      assertEquals("activity-failed", incident.cause());
      assertEquals(new DetailView("secret_missing", "Sem segredo."),
          incident.detail());
      assertFalse(incident.acceptsFailure());
    }
  }

  /** As linhas da falha da requisição, com a borda do erro dado. */
  private static List<ExtLogRecord> linesOfTheFailure(String code,
      String errorId) {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently(code, NOT_FOUND);
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(requesting(
            TestActivities.request("registrar"), caughtBy(errorId)),
            worker)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.activities().nextProjection();
      return log.warnings();
    }
  }

  @Test
  void theFailureTheBoundaryCatchesLeavesAWarningWithoutTheAnswer() {
    List<ExtLogRecord> lines = linesOfTheFailure("http_client_error",
        "recusa");

    assertEquals(
        List.of("Erro da etapa seguiu pela borda run=" + RUN
            + " etapa=registrar ativação=token-1 origem=activity"
            + " código=http_client_error borda=recusada operação="
            + WorkflowRig.CORRELATION),
        lines.stream().map(ExtLogRecord::getFormattedMessage).toList());
  }

  @Test
  void theFailureNobodyCatchesLeavesOnlyTheLineOfTheIncident() {
    List<ExtLogRecord> lines = linesOfTheFailure("secret_missing", "recusa");

    assertEquals(1, lines.size());
    assertTrue(lines.getFirst().getFormattedMessage()
        .startsWith("Atividade parou num incidente"));
  }

  @Test
  void anUncertainEffectRegisteredAsFailureReachesTheBoundary() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer(LOST);
    try (WorkflowRig rig = rigOf(requesting(
        TestActivities.request("registrar"), caughtBy(null)), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      IncidentOpened uncertain = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      workflow.resolveIncident(resolution("d-fail", "incident-1", "token-1",
          ResolutionInput.FAIL));
      Projection caught = rig.activities().nextProjection();

      assertEquals("uncertain-effect", uncertain.cause());
      assertTrue(uncertain.acceptsFailure());
      assertEquals("d-fail", caught.cause());
      assertEquals(new IncidentResolved("token-1", "incident-1", "fail"),
          caught.effects().get(0));
      assertEquals(new ErrorThrown("registrar", "registrar",
          "effect_uncertain", "effect_uncertain", "activity"),
          effectOf(ErrorThrown.class, caught));
      assertEquals(new ErrorCaught("registrar", "registrar", "recusada",
          "recusada", "effect_uncertain", true),
          effectOf(ErrorCaught.class, caught));
      assertEquals("r-recusada",
          effectOf(StepOpened.class, caught).step());
    }
  }

  @Test
  void anUncertainEffectWithoutCaptureBecomesAFailureThatCanBeRetried() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer(LOST);
    try (WorkflowRig rig = rigOf(
        requesting(TestActivities.request("registrar")), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      IncidentOpened uncertain = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      workflow.resolveIncident(resolution("d-fail", "incident-1", "token-1",
          ResolutionInput.FAIL));
      Projection failed = rig.activities().nextProjection();
      workflow.resolveIncident(resolution("d-retry", "incident-2", "token-1",
          ResolutionInput.RETRY));
      Projection retried = rig.activities().nextProjection();

      assertEquals(List.of(
          new IncidentResolved("token-1", "incident-1", "fail"),
          new IncidentOpened("token-1", "incident-2", "registrar",
              "registrar", "activity-failed", null, uncertain.form(),
              new DetailView("effect_uncertain", REGISTERED))),
          failed.effects());
      assertEquals(new ActivityStarted("token-2", "registrar", "registrar",
          "http.request.v1", "Requisição HTTP", "ERP", "w-1/r-1/token-2/2"),
          effectOf(ActivityStarted.class, retried));
    }
  }

  @Test
  void anOlderVersionDoesNotOfferToRegisterTheFailure() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer(LOST);
    try (WorkflowRig rig = rigOf(
        requesting(TestActivities.request("registrar")), worker,
        new Semantics(3))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      IncidentOpened uncertain = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      ResolutionInput failing = resolution("d-fail", "incident-1", "token-1",
          ResolutionInput.FAIL);
      WorkflowUpdateException refused = assertThrows(
          WorkflowUpdateException.class,
          () -> workflow.resolveIncident(failing));

      assertFalse(uncertain.acceptsFailure());
      assertEquals(ResolutionInput.INVALID_RESOLUTION,
          assertInstanceOf(ApplicationFailure.class, refused.getCause())
              .getType());
    }
  }

  @Test
  void anActivityRefusedBeforeTheCallReachesTheBoundary() {
    FakeActivityWorker worker = new FakeActivityWorker();
    Node registrar = TestActivities.block("registrar",
        NodeKind.AUTOMATED_TASK, TestActivities.HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "etapas.nada.caminho");
    try (WorkflowRig rig = rigOf(requesting(registrar, caughtBy(null)),
        worker)) {
      rig.start(RUN, List.of());
      BoundariesArmed armed = effectOf(BoundariesArmed.class,
          rig.activities().nextProjection());
      Projection caught = rig.activities().nextProjection();

      assertEquals(List.of("recusada"), armed.boundaries().stream()
          .map(ArmedBoundaryView::exception).toList());
      assertEquals(RUN + "/activity-ended-token-1", caught.cause());
      assertEquals(new ErrorThrown("registrar", "registrar",
          ActivityFailures.INVALID_INPUT, ActivityFailures.INVALID_INPUT,
          "activity"), effectOf(ErrorThrown.class, caught));
      assertEquals("r-recusada",
          effectOf(StepOpened.class, caught).step());
      assertTrue(worker.pendingCalls().isEmpty());
    }
  }

  /** A tarefa "t1" e o Fim "x", que lança o erro sem borda à volta. */
  private static Graph uncaughtError() {
    return graph(
        List.of(node("s", NodeKind.START), task("t1"),
            ErrorGraphs.throwing("x", "estoque")),
        List.of(link("s", "t1"), link("t1", "x")))
        .withDeclarations(ErrorGraphs.declarations());
  }

  @Test
  void theErrorNobodyCatchesLeavesAWarningWithTheStepAndTheCode() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(uncaughtError(),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(complete(RUN, effectOf(StepOpened.class,
          rig.activities().nextProjection())));
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());

      ExtLogRecord line = log.lineStartingWith("Erro sem captura");
      assertEquals(Level.WARN, line.getLevel());
      assertEquals("Erro sem captura; a etapa para num incidente run=" + RUN
          + " ativação=" + incident.activation()
          + " origem=unhandled-error código=" + ErrorGraphs.STOCK_CODE
          + " erro=SemEstoque operação=" + WorkflowRig.CORRELATION,
          line.getFormattedMessage());
    }
  }

  /** O ciclo em que nada espera: chega ao limite no próprio início. */
  private static Graph endlessCycle() {
    return graph(
        List.of(node("s", NodeKind.START), node("m1", NodeKind.MERGE),
            node("m2", NodeKind.MERGE)),
        List.of(link("s", "m1"), link("m1", "m2"), link("m2", "m1")));
  }

  @Test
  void theCycleThatPassesTheLimitStopsInAnIncidentThatCanBeRetried() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(endlessCycle(),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      workflow.resolveIncident(resolution("d-retry", incident.incident(),
          incident.activation(), ResolutionInput.RETRY));
      Projection retried = rig.activities().nextProjection();

      assertEquals("cycle-limit", incident.cause());
      assertEquals("m1", incident.step());
      assertNull(incident.form());
      assertEquals(new DetailView(null,
          "O ciclo passou 100 vezes por \"m1\" sem seguir adiante."),
          incident.detail());
      assertEquals(new IncidentResolved(incident.activation(), "incident-1",
          "retry"), retried.effects().get(0));
      assertEquals("incident-2",
          effectOf(IncidentOpened.class, retried).incident());

      ExtLogRecord line = log.lineStartingWith("Ciclo passou do máximo");
      assertEquals(Level.WARN, line.getLevel());
      assertEquals("Ciclo passou do máximo de voltas; a execução para num"
          + " incidente run=" + RUN + " ativação=" + incident.activation()
          + " origem=cycle-limit etapa=m1 máximo=100 operação="
          + WorkflowRig.CORRELATION, line.getFormattedMessage());
    }
  }

  private static Declarations errorsAndSignals() {
    Declarations errors = ErrorGraphs.declarations();
    Declarations signals = SignalGraphs.declarations();
    List<ItemDeclaration> items = new ArrayList<>(errors.itemDefinitions());
    items.addAll(signals.itemDefinitions());
    return new Declarations(items, errors.errors(), List.of(), List.of(),
        signals.signals());
  }

  /**
   * Dois caminhos que o mesmo sinal solta: o do subprocesso "sp" chega ao erro
   * "x", e o de fora, um evento depois, ao erro "y", que encerra tudo.
   */
  private static Graph twoErrorsInOneStep() {
    Graph inner = graph(
        List.of(node("is", NodeKind.START),
            SignalGraphs.waiting("w1", "parada"),
            ErrorGraphs.throwing("x", "estoque")),
        List.of(link("is", "w1"), link("w1", Ports.RECEIVED, "x")));
    return SignalGraphs.parallel(
        List.of(RunGraphs.subprocess("sp", inner)),
        List.of(SignalGraphs.waiting("w2", "parada"),
            SignalGraphs.throwing("z", NodeKind.THROW_EVENT, "fechado"),
            ErrorGraphs.throwing("y", "credito")))
        .withDeclarations(errorsAndSignals());
  }

  @Test
  void theErrorOfAStepAnotherErrorAlreadyEndedLeavesALineAndNoIncident() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(twoErrorsInOneStep(),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.signalBroadcast(
          new SignalBroadcast("d-1", SignalGraphs.STOP, Map.of()));
      Projection failed = rig.activities().nextProjection();

      assertEquals(List.of("y"),
          failed.effects().stream().filter(IncidentOpened.class::isInstance)
              .map(IncidentOpened.class::cast).map(IncidentOpened::step)
              .toList());
      assertEquals(
          List.of("Erro sem captura numa etapa que já saiu; nada muda run="
              + RUN + " etapa=sp/x código=" + ErrorGraphs.STOCK_CODE
              + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Erro sem captura numa etapa"));
    }
  }

  @Test
  void theUncertainEffectRegisteredAsFailureLeavesAWarning() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer(LOST);
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(
            requesting(TestActivities.request("registrar")), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.activities().nextProjection();
      workflow.resolveIncident(resolution("d-fail", "incident-1", "token-1",
          ResolutionInput.FAIL));
      rig.activities().nextProjection();

      ExtLogRecord line = log.lineStartingWith("Efeito incerto registrado");
      assertEquals(Level.WARN, line.getLevel());
      assertEquals("Efeito incerto registrado como falha; a etapa para num"
          + " incidente run=" + RUN + " ativação=token-1"
          + " origem=activity-failed código=effect_uncertain operação="
          + WorkflowRig.CORRELATION, line.getFormattedMessage());
    }
  }

  @Test
  void anErrorEndNoBoundaryCatchesStopsInAnIncidentThatCanBeConfirmed() {
    try (WorkflowRig rig = WorkflowRig.of(uncaughtError(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened t1 = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(complete(RUN, t1));
      Projection stopped = rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class, stopped);
      workflow.resolveIncident(resolution("d-confirm", "incident-1",
          incident.activation(), ResolutionInput.CONFIRM));
      Projection confirmed = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(new ErrorThrown("x", "x", ErrorGraphs.STOCK_CODE,
          "SemEstoque", "event"), effectOf(ErrorThrown.class, stopped));
      assertEquals("unhandled-error", incident.cause());
      assertEquals("x", incident.step());
      assertNull(incident.form());
      assertEquals(new DetailView(ErrorGraphs.STOCK_CODE,
          "O erro \"SemEstoque\" não foi capturado."), incident.detail());
      assertEquals(new IncidentResolved(incident.activation(), "incident-1",
          "confirm"), confirmed.effects().get(0));
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theBoundaryOfTheMotherCatchesTheErrorTheChildDoesNotCatch() {
    try (WorkflowRig rig = motherRig(catchingMother())) {
      RunWorkflow mother = rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      StepOpened pay = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf(CHILD));
      rig.client().newWorkflowStub(RunWorkflow.class, CHILD)
          .decide(complete(CHILD, pay));
      Projection propagated = rig.activities().nextProjectionOf(CHILD);
      Projection caught = rig.activities().nextProjectionOf(RUN);
      mother.decide(complete(RUN, effectOf(StepOpened.class, caught)));
      RunView done = rig.stub(RUN).getResult(RunView.class);
      RunView child = rig.stub(CHILD).getResult(RunView.class);

      assertEquals(new ErrorPropagated(ErrorGraphs.STOCK_CODE, "SemEstoque"),
          effectOf(ErrorPropagated.class, propagated));
      assertEquals(new RunView.ErrorView(ErrorGraphs.STOCK_CODE,
          "SemEstoque", Map.of()), child.error());
      assertEquals(new ChildClosed("token-1", CHILD, "completed"),
          caught.effects().get(0));
      assertEquals(new ErrorThrown("sp", "sp", ErrorGraphs.STOCK_CODE,
          "SemEstoque", "child"), effectOf(ErrorThrown.class, caught));
      assertEquals(new ErrorCaught("sp", "sp", "b", "b",
          ErrorGraphs.STOCK_CODE, false), effectOf(ErrorCaught.class, caught));
      assertEquals("r-b", effectOf(StepOpened.class, caught).step());
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theErrorOfTheChildNobodyCatchesStopsTheMotherInAnIncident() {
    try (WorkflowRig rig = motherRig(plainMother())) {
      rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      StepOpened pay = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf(CHILD));
      rig.client().newWorkflowStub(RunWorkflow.class, CHILD)
          .decide(complete(CHILD, pay));
      rig.activities().nextProjectionOf(CHILD);
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjectionOf(RUN));

      assertEquals("unhandled-error", incident.cause());
      assertEquals("sp", incident.step());
      assertEquals(new DetailView(ErrorGraphs.STOCK_CODE,
          "O erro \"SemEstoque\" não foi capturado."), incident.detail());
    }
  }

  /** A mãe que chama a versão cuja requisição é recusada pelo destino. */
  private static WorkflowRig failingChildRig(Graph mother,
      FakeActivityWorker worker) {
    worker.failPermanently("http_client_error", NOT_FOUND);
    WorkflowRig rig = rigOf(mother, worker);
    Graph called = requesting(TestActivities.request("registrar"));
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(WorkflowRig.document(called), List.of(),
            Semantics.CURRENT.number()));
    return rig;
  }

  @Test
  void theFailedActivityOfTheChildReachesTheBoundaryOfTheCall() {
    Graph mother = ErrorGraphs.guarded(calling(),
        ErrorGraphs.catching("b", "sp", null));
    try (WorkflowRig rig = failingChildRig(mother,
        new FakeActivityWorker())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      rig.activities().nextProjectionOf(CHILD);
      Projection propagated = rig.activities().nextProjectionOf(CHILD);
      Projection caught = rig.activities().nextProjectionOf(RUN);
      workflow.decide(complete(RUN, effectOf(StepOpened.class, caught)));
      RunView done = rig.stub(RUN).getResult(RunView.class);
      RunView child = rig.stub(CHILD).getResult(RunView.class);

      assertEquals("http_client_error",
          effectOf(ErrorPropagated.class, propagated).errorCode());
      assertEquals("http_client_error", child.error().code());
      assertEquals(
          new ErrorCaught("sp", "sp", "b", "b", "http_client_error", true),
          effectOf(ErrorCaught.class, caught));
      assertEquals("r-b", effectOf(StepOpened.class, caught).step());
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theFailedActivityNobodyCatchesStaysInTheChildAndCanBeRetried() {
    try (WorkflowRig rig = failingChildRig(plainMother(),
        new FakeActivityWorker())) {
      RunWorkflow mother = rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      rig.activities().nextProjectionOf(CHILD);
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjectionOf(CHILD));
      rig.client().newWorkflowStub(RunWorkflow.class, CHILD)
          .resolveIncident(resolution("d-retry", incident.incident(),
              incident.activation(), ResolutionInput.RETRY));
      Projection retried = rig.activities().nextProjectionOf(CHILD);

      assertEquals("activity-failed", incident.cause());
      assertEquals("token-2",
          effectOf(ActivityStarted.class, retried).activation());
      assertEquals(RunView.RUNNING, mother.view().status());
    }
  }
}
