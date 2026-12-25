package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCompleted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DetailView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A atividade do worker Go (ADR 0044), servida no teste por uma atividade
 * Java de mesmo nome: o resultado, os incidentes e as resoluções na
 * semântica 3, e a tarefa de pessoa na semântica 2.
 */
class InterpreterWorkflowActivitiesTest {

  private static final String RUN = "r-1";
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());
  private static final ConnectionDocument MAIL = new ConnectionDocument(
      "c-mail", "SES", "email", "respostas@example.com", 2, null, null,
      false, 30, List.of("example.com", "example.org"));
  private static final String NOT_FOUND = "O destino respondeu 404.";
  private static final String LOST = "A resposta não chegou depois do envio.";

  /** A requisição "registrar" e a tarefa "after", que lê o status dela. */
  private static Graph flow(Node registrar) {
    Node after = RunGraphs.withFields(task("after"),
        RunGraphs.field("status", "number")
            .withInitial("etapas.registrar.status"));
    return graph(
        List.of(node("s", NodeKind.START), registrar, after, end("e")),
        List.of(link("s", "registrar"), link("registrar", "after"),
            link("after", "e")));
  }

  /** A tarefa "ask", com o caminho, antes da requisição que o lê. */
  private static Graph asked() {
    Node ask = RunGraphs.withFields(task("ask"),
        StepField.of("caminho", "Caminho", "text"));
    Node registrar = TestActivities.block("registrar",
        NodeKind.AUTOMATED_TASK, TestActivities.HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "etapas.ask.caminho");
    Node after = RunGraphs.withFields(task("after"),
        RunGraphs.field("status", "number")
            .withInitial("etapas.registrar.status"));
    return graph(
        List.of(node("s", NodeKind.START), ask, registrar, after, end("e")),
        List.of(link("s", "ask"), link("ask", "registrar"),
            link("registrar", "after"), link("after", "e")));
  }

  /** O envio de e-mail pela conexão "c-mail", que leva ao fim. */
  private static Graph mailed() {
    Node send = TestActivities.block("enviar", NodeKind.AUTOMATED_TASK,
        TestActivities.EMAIL_SEND, "c-mail", "to", "\"ana@example.com\"",
        "subject", "\"Oi\"", "body", "\"Olá\"");
    return graph(List.of(node("s", NodeKind.START), send, end("e")),
        List.of(link("s", "enviar"), link("enviar", "e")));
  }

  private static WorkflowRig rigOf(Graph graph, FakeActivityWorker worker) {
    WorkflowRig rig = WorkflowRig.withActivityWorker(graph,
        Semantics.CURRENT, worker);
    rig.activities().connection(ERP);
    return rig;
  }

  /** Começa a execução iniciada pela pessoa dada. */
  private static RunWorkflow start(WorkflowRig rig, String startedBy) {
    RunWorkflow workflow = rig.client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(RUN)
            .setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::run, new RunInput(WorkflowRig.WORKSPACE,
        RUN, "p-buy", 2, List.of(), WorkflowRig.CAUSE,
        WorkflowRig.CORRELATION, null, null, startedBy));
    return workflow;
  }

  private static DecisionInput complete(StepOpened step,
      Map<String, Object> values) {
    return new DecisionInput("e-" + step.step(),
        RUN + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), values, null, null);
  }

  private static ResolutionInput resolution(String deliveryId, String kind,
      Map<String, Object> values) {
    return new ResolutionInput(deliveryId, "incident-1", "token-1", kind,
        null, values, null, null, null);
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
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

  private static List<String> fieldIds(IncidentOpened incident) {
    return incident.form().fields().stream().map(FieldView::id).toList();
  }

  /**
   * NOTE: o histórico deste cenário é o {@code activities} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theActivityRunsInTheWorkerAndItsOutputReachesTheNextStep() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.answer(Map.of("status", 201, "body", "criado"), "HTTP 201");
    try (WorkflowRig rig = rigOf(asked(), worker)) {
      RunWorkflow workflow = start(rig, "p-starter");
      StepOpened ask = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(complete(ask, Map.of("caminho", "/pedidos")));
      Projection started = rig.activities().nextProjection();
      Map<String, Object> call = worker.nextCall();
      Projection ended = rig.activities().nextProjection();
      StepOpened after = effectOf(StepOpened.class, ended);
      workflow.decide(complete(after, Map.of()));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(new ActivityStarted("token-2", "registrar", "registrar",
          "http.request.v1", "Requisição HTTP", "ERP", "w-1/r-1/token-2/1"),
          effectOf(ActivityStarted.class, started));
      assertEquals(Map.of("workspaceId", "w-1", "runId", RUN, "activationId",
          "token-2", "effectKey", "w-1/r-1/token-2/1", "activity",
          Map.of("name", "http.request", "version", 1), "connection",
          Map.of("id", "c-erp", "type", "http", "destination",
              "https://erp.example.com", "capacity", 5, "idempotencyHeader",
              "Idempotency-Key", "secretConfigured", true, "ratePerMinute",
              120),
          "input", Map.of("method", "POST", "path", "/pedidos"), "origin",
          Map.of("personId", "p-starter")), call);
      assertEquals(RUN + "/activity-ended-token-2", ended.cause());
      assertEquals(new ActivityCompleted("token-2", "HTTP 201"),
          ended.effects().get(0));
      assertEquals(Map.of("status", 201.0, "body", "criado"),
          ended.steps().data().get("registrar").values());
      assertEquals(Map.of("status", "201"), after.form().initialValues());
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(List.of(new ConnectionRequest("w-1", "c-erp", RUN,
          WorkflowRig.CORRELATION)),
          rig.activities().connectionReads());
      rig.recordHistory(RUN, "activities");
    }
  }

  @Test
  void theEmailConnectionCarriesTheRateAndTheAllowedRecipientDomains() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.answer(Map.of("messageId", "m-1"), "E-mail enviado");
    try (WorkflowRig rig = rigOf(mailed(), worker)) {
      rig.activities().connection(MAIL);
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Map<String, Object> call = worker.nextCall();

      assertEquals(Map.of("id", "c-mail", "type", "email", "destination",
          "respostas@example.com", "capacity", 2, "secretConfigured", false,
          "ratePerMinute", 30, "allowedRecipientDomains",
          List.of("example.com", "example.org")), call.get("connection"));
    }
  }

  @Test
  void aConnectionWithoutTheRateAndTheDomainsSendsNeitherField() {
    FakeActivityWorker worker = new FakeActivityWorker();
    try (WorkflowRig rig = rigOf(flow(TestActivities.request("registrar")),
        worker)) {
      rig.activities().connection(new ConnectionDocument("c-erp", "ERP",
          "http", "https://erp.example.com", 5, "Idempotency-Key", null, true,
          null, null));
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Map<String, Object> call = worker.nextCall();

      assertEquals(Map.of("id", "c-erp", "type", "http", "destination",
          "https://erp.example.com", "capacity", 5, "idempotencyHeader",
          "Idempotency-Key", "secretConfigured", true),
          call.get("connection"));
    }
  }

  @Test
  void aPermanentFailureOpensAnIncidentAndTheRetryRunsTheNextAttempt() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently("http_client_error", NOT_FOUND);
    try (WorkflowRig rig = rigOf(flow(TestActivities.request("registrar")),
        worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Map<String, Object> first = worker.nextCall();
      Projection stopped = rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class, stopped);
      workflow.resolveIncident(resolution("d-retry", ResolutionInput.RETRY,
          Map.of()));
      Projection retried = rig.activities().nextProjection();
      Map<String, Object> second = worker.nextCall();
      Projection ended = rig.activities().nextProjection();

      assertEquals(RUN + "/activity-ended-token-1", stopped.cause());
      assertEquals("token-1", incident.activation());
      assertEquals("incident-1", incident.incident());
      assertEquals("activity-failed", incident.cause());
      assertEquals(new DetailView("http_client_error", NOT_FOUND),
          incident.detail());
      assertEquals(List.of("status", "body"), fieldIds(incident));
      assertEquals(Map.of(), incident.form().initialValues());
      assertEquals("w-1/r-1/token-1/1", first.get("effectKey"));
      assertEquals(new IncidentResolved("token-1", "incident-1",
          ResolutionInput.RETRY), retried.effects().get(0));
      assertEquals("w-1/r-1/token-2/2",
          effectOf(ActivityStarted.class, retried).effectKey());
      assertEquals("w-1/r-1/token-2/2", second.get("effectKey"));
      assertEquals(new ActivityCompleted("token-2", "HTTP 201"),
          ended.effects().get(0));
      assertEquals("after", effectOf(StepOpened.class, ended).step());
    }
  }

  @Test
  void aPermanentFailureSkippedFollowsWithoutTheResult() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently("secret_missing", "A conexão não tem o segredo.");
    try (WorkflowRig rig = rigOf(flow(TestActivities.request("registrar")),
        worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.activities().nextProjection();
      workflow.resolveIncident(resolution("d-skip", ResolutionInput.SKIP,
          Map.of()));
      Projection skipped = rig.activities().nextProjection();

      assertEquals(new IncidentResolved("token-1", "incident-1",
          ResolutionInput.SKIP), skipped.effects().get(0));
      assertEquals("after", effectOf(StepOpened.class, skipped).step());
      assertEquals(Map.of(), workflow.view().data().get("registrar"));
      worker.nextCall();
      assertTrue(worker.pendingCalls().isEmpty());
    }
  }

  @Test
  void aLostAnswerOpensAnUncertainIncidentThatConfirmsWithTheValues() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer(LOST);
    try (WorkflowRig rig = rigOf(flow(TestActivities.request("registrar")),
        worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      String skip = refusalOf(() -> workflow.resolveIncident(resolution(
          "d-skip", ResolutionInput.SKIP, Map.of())));
      workflow.resolveIncident(resolution("d-confirm",
          ResolutionInput.CONFIRM,
          Map.of("status", 202.0, "body", "conferido")));
      Projection confirmed = rig.activities().nextProjection();

      assertEquals("uncertain-effect", incident.cause());
      assertEquals(new DetailView(null, LOST), incident.detail());
      assertEquals(List.of("status", "body"), fieldIds(incident));
      assertEquals(ResolutionInput.INVALID_RESOLUTION, skip);
      assertEquals(new IncidentResolved("token-1", "incident-1",
          ResolutionInput.CONFIRM), confirmed.effects().get(0));
      assertEquals(Map.of("status", "202"),
          effectOf(StepOpened.class, confirmed).form().initialValues());
      assertEquals(Map.of("status", 202.0, "body", "conferido"),
          workflow.view().data().get("registrar"));
    }
  }

  @Test
  void aLostAnswerRetriedRunsAgainWithANewEffectKey() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.loseTheAnswer(LOST);
    try (WorkflowRig rig = rigOf(flow(TestActivities.request("registrar")),
        worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      Map<String, Object> first = worker.nextCall();
      rig.activities().nextProjection();
      workflow.resolveIncident(resolution("d-retry", ResolutionInput.RETRY,
          Map.of()));
      rig.activities().nextProjection();
      Map<String, Object> second = worker.nextCall();
      Projection ended = rig.activities().nextProjection();

      assertEquals("w-1/r-1/token-1/1", first.get("effectKey"));
      assertEquals("w-1/r-1/token-2/2", second.get("effectKey"));
      assertEquals(new ActivityCompleted("token-2", "HTTP 201"),
          ended.effects().get(0));
    }
  }

  @Test
  void aMissingConnectionOpensTheIncidentWithoutCallingTheWorker() {
    FakeActivityWorker worker = new FakeActivityWorker();
    try (WorkflowRig rig = WorkflowRig.withActivityWorker(
        flow(TestActivities.request("registrar")), Semantics.CURRENT,
        worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection stopped = rig.activities().nextProjection();
      rig.activities().connection(ERP);
      workflow.resolveIncident(resolution("d-retry", ResolutionInput.RETRY,
          Map.of()));
      Projection retried = rig.activities().nextProjection();

      assertEquals(List.of(new IncidentOpened("token-1", "incident-1",
          "registrar", "registrar", "activity-failed", null,
          effectOf(IncidentOpened.class, stopped).form(),
          new DetailView(ActivityFailures.CONNECTION_NOT_FOUND,
              "A conexão do bloco não existe mais no espaço."))),
          stopped.effects());
      assertEquals(new ActivityStarted("token-2", "registrar", "registrar",
          "http.request.v1", "Requisição HTTP", "ERP", "w-1/r-1/token-2/2"),
          effectOf(ActivityStarted.class, retried));
      assertEquals("w-1/r-1/token-2/2", worker.nextCall().get("effectKey"));
    }
  }

  @Test
  void anInputThatCannotBeComputedOpensTheIncidentWithTheField() {
    FakeActivityWorker worker = new FakeActivityWorker();
    Node registrar = TestActivities.block("registrar",
        NodeKind.AUTOMATED_TASK, TestActivities.HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "etapas.nada.caminho");
    try (WorkflowRig rig = rigOf(flow(registrar), worker)) {
      rig.start(RUN, List.of());
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());

      assertEquals("activity-failed", incident.cause());
      assertEquals(ActivityFailures.INVALID_INPUT, incident.detail().code());
      assertTrue(incident.detail().message().startsWith(
          "A entrada da atividade não pôde ser calculada: path: "),
          incident.detail().message());
      assertTrue(rig.activities().connectionReads().isEmpty());
      assertTrue(worker.pendingCalls().isEmpty());
    }
  }

  @Test
  void theSecondSemanticsStillOpensTheStepForAPerson() {
    FakeActivityWorker worker = new FakeActivityWorker();
    try (WorkflowRig rig = WorkflowRig.withActivityWorker(
        flow(TestActivities.request("registrar")), new Semantics(2),
        worker)) {
      rig.activities().connection(ERP);
      rig.start(RUN, List.of());
      StepOpened registrar = effectOf(StepOpened.class,
          rig.activities().nextProjection());

      assertEquals("registrar", registrar.step());
      assertEquals("automated-task", registrar.form().kind());
      assertTrue(rig.activities().connectionReads().isEmpty());
      assertTrue(worker.pendingCalls().isEmpty());
    }
  }

  @Test
  void thePauseReachesTheSafePointOnlyAfterTheActivityInProgressEnds() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (WorkflowRig rig = rigOf(flow(TestActivities.request("registrar")),
        worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.pause();
      worker.release();
      Projection ended = rig.activities().nextProjection();
      EngineResult paused = rig.activities().nextResult();
      workflow.resume();
      EngineResult resumed = rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();

      assertEquals(List.of(new ActivityCompleted("token-1", "HTTP 201")),
          ended.effects());
      assertEquals(EngineResult.PAUSED, paused.state());
      assertTrue(rig.activities().calls().indexOf(ended) < rig.activities()
          .calls().indexOf(paused));
      assertEquals(EngineResult.RUNNING, resumed.state());
      assertEquals("after", effectOf(StepOpened.class, released).step());
    }
  }
}
