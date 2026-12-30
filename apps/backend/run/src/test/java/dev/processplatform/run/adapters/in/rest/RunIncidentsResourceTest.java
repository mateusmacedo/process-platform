package dev.processplatform.run.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskForm;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class RunIncidentsResourceTest extends ResourceTestBase {

  private static final String INCIDENTS = "/v1/workspaces/w-1/incidents";
  private static final String RESOLUTIONS = RUNS
      + "/r-1/incidents/incident-1/resolutions";
  private static final String RETRY = "{\"kind\":\"retry\"}";

  private static Response post(String key, String body) {
    return given().header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).when().post(RESOLUTIONS);
  }

  private static Authorship bySystem(String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        STARTED);
  }

  private static TaskForm approvalForm() {
    return new TaskForm(TaskForm.StepKind.APPROVAL, TaskForm.Resolution.CHOOSE,
        List.of(new TaskForm.Option("approved", "Aprovado"),
            new TaskForm.Option("rejected", "Rejeitado")),
        List.of(),
        List.of(new TaskForm.FormField("nota", "Nota",
            TaskForm.FieldType.TEXT, true, List.of())),
        Map.of("nota", "rascunho"));
  }

  /** A aprovação vencida que abriu um incidente. */
  private ProcessRun storeTaskIncident() {
    return storeTaskIncident(approvalForm());
  }

  private ProcessRun storeTaskIncident(TaskForm form) {
    ProcessRun stopped = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"), new ActivationId("token-1"),
            "n-ok", "Aprovar", Incident.Cause.TASK_EXPIRED, Optional.empty(),
            Optional.of(form)), bySystem("evt-expired"))
        .state();
    runs.put(WORKSPACE, stopped);
    return stopped;
  }

  /** O marco cuja espera por vaga venceu. */
  private void storeCapacityIncident() {
    ProcessRun stopped = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.MilestoneReached(
            new ActivationId("milestone-1"), "n-ok", "Aprovar", "approved"),
            bySystem("evt-step"))
        .state()
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"), new ActivationId("milestone-1"),
            "n-ok", "Aprovar", Incident.Cause.CAPACITY_EXPIRED,
            Optional.of("approved"), Optional.empty()),
            bySystem("evt-expired"))
        .state();
    runs.put(WORKSPACE, stopped);
  }

  @Test
  void listsTheOpenIncidentsWithTheFormOfTheTask() {
    storeTaskIncident();

    given().when().get(INCIDENTS + "?state=open").then().statusCode(200)
        .body("items", hasSize(1)).body("nextCursor", nullValue())
        .body("items[0].incidentId", is("incident-1"))
        .body("items[0].runId", is("r-1"))
        .body("items[0].activationId", is("token-1"))
        .body("items[0].step", is("n-ok"))
        .body("items[0].stepName", is("Aprovar"))
        .body("items[0].cause", is("task-expired"))
        .body("items[0].state", is("open"))
        .body("items[0].openedAt", is("2026-12-10T12:00:00Z"))
        .body("items[0].allowedResolutions",
            contains("retry", "skip", "confirm", "reassign"))
        .body("items[0].milestone", nullValue())
        .body("items[0].resolution", is("choose"))
        .body("items[0].choices.id", contains("approved", "rejected"))
        .body("items[0].fields[0].id", is("nota"))
        .body("items[0].fields[0].required", is(true))
        .body("items[0].fields[0].itemType", nullValue())
        .body("items[0].fields[0].options", nullValue())
        .body("items[0].fields[0].key", nullValue())
        .body("items[0].fields[0].visibleWhen", nullValue())
        .body("items[0].initialValues.nota", is("rascunho"))
        .body("items[0].cardId", is("c-1"))
        .body("items[0].boardId", is("b-1"))
        .body("items[0].processId", is("p-buy"))
        .body("items[0].processVersion", is(2))
        .body("items[0].processName", is("Compras"));
  }

  @Test
  void theFormOfTheIncidentShowsTheSubfieldsOfAGroup() {
    storeTaskIncident(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(
            new TaskForm.FormField("socios", "Sócios",
                TaskForm.FieldType.GROUP, true, List.of(), Optional.empty(),
                Optional.empty(), Optional.empty(),
                List.of(new TaskForm.FormField("nome", "Nome",
                    TaskForm.FieldType.TEXT, true, List.of()))),
            new TaskForm.FormField("nota", "Nota", TaskForm.FieldType.TEXT,
                false, List.of())),
        Map.of()));

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].fields[0].type", is("group"))
        .body("items[0].fields[0].fields.id", contains("nome"))
        .body("items[0].fields[0].fields[0].fields", nullValue())
        .body("items[0].fields[1].fields", nullValue());
  }

  @Test
  void theFormOfTheIncidentTellsWhichFieldShowsAndWhen() {
    storeTaskIncident(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(
            new TaskForm.FormField("f-1", "Novo",
                TaskForm.FieldType.CHECKBOX, false, List.of(),
                Optional.empty(), Optional.of("novo"), Optional.empty()),
            new TaskForm.FormField("f-2", "Nome", TaskForm.FieldType.TEXT,
                true, List.of(), Optional.empty(), Optional.of("nome"),
                Optional.of("formulario.novo"))),
        Map.of()));

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].fields.key", contains("novo", "nome"))
        .body("items[0].fields[0].visibleWhen", nullValue())
        .body("items[0].fields[1].visibleWhen", is("formulario.novo"));
  }

  @Test
  void theCapacityIncidentHasTheMilestoneAndNoForm() {
    storeCapacityIncident();

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].cause", is("capacity-expired"))
        .body("items[0].milestone", is("approved"))
        .body("items[0].allowedResolutions", contains("retry", "skip"))
        .body("items[0].resolution", nullValue())
        .body("items[0].choices", hasSize(0))
        .body("items[0].fields", hasSize(0));
  }

  @Test
  void theIncidentOfTheActivityHasTheResultFormAndTheDetailOfTheWorker() {
    TaskForm result = new TaskForm(TaskForm.StepKind.AUTOMATED_TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(new TaskForm.FormField("status", "Status da resposta",
            TaskForm.FieldType.NUMBER, true, List.of())),
        Map.of());
    ProcessRun stopped = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"), new ActivationId("token-1"),
            "reg", "Registrar", Incident.Cause.UNCERTAIN_EFFECT,
            Optional.empty(), Optional.of(result),
            Optional.of(new Incident.Detail(Optional.empty(),
                "A resposta não chegou."))),
            bySystem("evt-lost"))
        .state();
    runs.put(WORKSPACE, stopped);

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].cause", is("uncertain-effect"))
        .body("items[0].allowedResolutions", contains("confirm", "retry"))
        .body("items[0].resolution", is("complete"))
        .body("items[0].fields[0].id", is("status"))
        .body("items[0].detail.code", nullValue())
        .body("items[0].detail.message", is("A resposta não chegou."));
  }

  @Test
  void theUncertainEffectCanBeRegisteredAsAFailureWhenItIsOffered() {
    ProcessRun stopped = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"), new ActivationId("token-1"),
            "reg", "Registrar", Incident.Cause.UNCERTAIN_EFFECT,
            Optional.empty(), Optional.empty(),
            Optional.of(new Incident.Detail(Optional.empty(),
                "A resposta não chegou.")),
            true), bySystem("evt-lost"))
        .state();
    runs.put(WORKSPACE, stopped);

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].allowedResolutions",
            contains("confirm", "retry", "fail"));
    post("k-fail", "{\"kind\":\"fail\"}").then().statusCode(202)
        .body("kind", is("fail"));
  }

  @Test
  void theUnhandledErrorIncidentOnlyAcceptsTheConfirmation() {
    ProcessRun stopped = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"), new ActivationId("token-1"),
            "fim", "Fim", Incident.Cause.UNHANDLED_ERROR, Optional.empty(),
            Optional.empty(),
            Optional.of(new Incident.Detail(Optional.of("NO_STOCK"),
                "O erro \"Sem estoque\" não foi capturado."))),
            bySystem("evt-thrown"))
        .state();
    runs.put(WORKSPACE, stopped);

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].cause", is("unhandled-error"))
        .body("items[0].allowedResolutions", contains("confirm"))
        .body("items[0].detail.code", is("NO_STOCK"));
    post("k-fail", "{\"kind\":\"fail\"}").then().statusCode(422)
        .body("error.code", is("resolution_not_allowed"));
  }

  private void storeClockIncident(Incident.Cause cause, String message) {
    runs.put(WORKSPACE, store("r-1", "c-1", 0)
        .project(new InterpreterEffect.IncidentOpened(
            new IncidentId("incident-1"),
            new ActivationId("boundary-incident-1"), "n-ok", "Aprovar", cause,
            Optional.empty(), Optional.empty(),
            Optional.of(new Incident.Detail(Optional.empty(), message))),
            bySystem("evt-clock"))
        .state());
  }

  @Test
  void theRepetitionThatWasNotCalculatedOnlyAcceptsToBeSkipped() {
    storeClockIncident(Incident.Cause.TIMER_NOT_EVALUATED,
        "A repetição não pôde ser calculada.");

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].activationId", is("boundary-incident-1"))
        .body("items[0].cause", is("timer-not-evaluated"))
        .body("items[0].allowedResolutions", contains("skip"))
        .body("items[0].detail.code", nullValue())
        .body("items[0].detail.message",
            is("A repetição não pôde ser calculada."));
    post("k-skip", "{\"kind\":\"skip\"}").then().statusCode(202)
        .body("kind", is("skip"));
  }

  @Test
  void theHistoryNearTheLimitOnlyAcceptsAnotherTry() {
    storeClockIncident(Incident.Cause.HISTORY_LIMIT,
        "O histórico está perto do limite.");

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].cause", is("history-limit"))
        .body("items[0].allowedResolutions", contains("retry"));
    post("k-skip", "{\"kind\":\"skip\"}").then().statusCode(422)
        .body("error.code", is("resolution_not_allowed"));
    post("k-retry", "{\"kind\":\"retry\"}").then().statusCode(202)
        .body("kind", is("retry"));
  }

  @Test
  void theTaskIncidentHasNoDetail() {
    storeTaskIncident();

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].detail", nullValue());
  }

  @Test
  void theListRefusesAnotherStateAndNeedsTheReadPermission() {
    given().when().get(INCIDENTS + "?state=resolved").then().statusCode(400)
        .body("error.code", is("invalid_input"));
    grant(List.of());
    given().when().get(INCIDENTS).then().statusCode(403);
  }

  @Test
  void theRunShowsTheActivationThatWaitsForTheActivityWithItsTitle() {
    ProcessRun waiting = store("r-1", "c-1", 0)
        .project(new InterpreterEffect.ActivityStarted(
            new ActivationId("token-1"), "reg", "Registrar",
            "http.request.v1", "Requisição HTTP", "ERP", "w-1/r-1/token-1/1"),
            bySystem("evt-step"))
        .state();
    runs.put(WORKSPACE, waiting);

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].waiting", is("activity"))
        .body("activations[0].activityTitle", is("Requisição HTTP"))
        .body("activations[0].taskId", nullValue());
  }

  @Test
  void theRunShowsTheActivationStoppedInTheIncident() {
    storeTaskIncident();

    given().when().get(RUNS + "/r-1").then().statusCode(200)
        .body("activations[0].waiting", is("incident"))
        .body("activations[0].incidentId", is("incident-1"))
        .body("activations[0].taskId", nullValue());
  }

  @Test
  void recordsTheResolutionForTheWorkerAndAnswersWithTheReceipt() {
    storeTaskIncident();

    post("k-1", "{\"kind\":\"confirm\",\"exit\":\"rejected\","
        + "\"values\":{\"nota\":\"sem orçamento\",\"valor\":3,"
        + "\"itens\":[\"a\",1],\"vazio\":null,\"ok\":true},"
        + "\"note\":\"revisto\"}")
        .then().statusCode(202).body("incidentId", is("incident-1"))
        .body("kind", is("confirm")).body("requestedAt", notNullValue());

    RunFact.IncidentResolutionRequested fact = (RunFact.IncidentResolutionRequested) runs
        .facts().get(0);
    assertEquals("run.incident-resolution-requested.v1", fact.type());
    assertEquals("p-ana", fact.occurrence().actor());
    assertEquals(Optional.of("rejected"), fact.exit());
    assertEquals(3.0, fact.values().get("valor"));
    assertEquals(List.of("a", 1.0), fact.values().get("itens"));
    assertEquals(Optional.of("revisto"), fact.note());
  }

  @Test
  void theSameResolutionAgainAnswersTheSameReceiptWithoutWriting() {
    storeTaskIncident();
    String first = post("k-1", RETRY).then().statusCode(202).extract()
        .path("requestedAt");

    String again = post("k-1", RETRY).then().statusCode(202).extract()
        .path("requestedAt");

    assertEquals(first, again);
    assertEquals(1, runs.facts().size());
  }

  @Test
  void aSecondResolutionWithAnotherKeyIsRefused() {
    storeTaskIncident();
    post("k-1", RETRY).then().statusCode(202);

    post("k-2", RETRY).then().statusCode(409)
        .body("error.code", is("incident_resolved"));
  }

  @Test
  void aResolutionTheIncidentDoesNotAcceptIsUnprocessable() {
    storeCapacityIncident();

    post("k-1", "{\"kind\":\"confirm\"}").then().statusCode(422)
        .body("error.code", is("resolution_not_allowed"));
  }

  @Test
  void aResolutionInThePauseIsRefused() {
    ProcessRun pausing = storeTaskIncident()
        .requestPause(Optional.empty(), new Authorship(WORKSPACE,
            Actor.of(new PersonId("p-ana")), new IdempotencyKey("k-p"),
            STARTED))
        .state();
    runs.put(WORKSPACE, pausing);

    post("k-1", RETRY).then().statusCode(409)
        .body("error.code", is("run_paused"));
  }

  @Test
  void theReassignmentTakesAPersonARoleOrAnyone() {
    storeTaskIncident();

    post("k-1", "{\"kind\":\"reassign\",\"assignee\":{\"kind\":\"role\","
        + "\"id\":\"r-fin\"}}").then().statusCode(202);

    RunFact.IncidentResolutionRequested fact = (RunFact.IncidentResolutionRequested) runs
        .facts().get(0);
    assertEquals(Optional.of(new TaskAssignee(TaskAssignee.Kind.ROLE,
        "r-fin")), fact.assignee());
  }

  @Test
  void theReassignmentToAnyoneHasNoAssignee() {
    storeTaskIncident();

    post("k-1", "{\"kind\":\"reassign\",\"assignee\":{\"kind\":\"anyone\"}}")
        .then().statusCode(202);

    RunFact.IncidentResolutionRequested fact = (RunFact.IncidentResolutionRequested) runs
        .facts().get(0);
    assertEquals(Optional.empty(), fact.assignee());
  }

  @Test
  void refusesTheBodyOutOfTheRules() {
    storeTaskIncident();

    post("k-1", "{\"kind\":\"other\"}").then().statusCode(400);
    post("k-2", "{\"kind\":\"reassign\",\"assignee\":{\"kind\":\"person\"}}")
        .then().statusCode(400).body("error.code", is("invalid_input"));
    post("k-3", "{\"kind\":\"reassign\",\"assignee\":{\"kind\":\"anyone\","
        + "\"id\":\"p-1\"}}").then().statusCode(400);
    post("k-4", "{\"kind\":\"confirm\",\"exit\":\"approved\","
        + "\"values\":{\"nota\":{\"x\":1}}}").then().statusCode(400);
    post("k-5", "{\"kind\":\"confirm\",\"exit\":\"approved\","
        + "\"values\":{\"itens\":[true]}}").then().statusCode(400);
    post("k-6", "{\"kind\":\"skip\"}").then().statusCode(400)
        .body("error.message", is("Escolha a saída da etapa."));
    given().contentType(ContentType.JSON).body(RETRY).when()
        .post(RESOLUTIONS).then().statusCode(400);
    assertEquals(0, runs.facts().size());
  }

  private static Response confirmRows(String key, String rows) {
    return post(key, "{\"kind\":\"confirm\",\"exit\":\"approved\","
        + "\"values\":{\"socios\":" + rows + "}}");
  }

  @Test
  void theConfirmationTakesTheRowsOfAGroup() {
    storeTaskIncident();

    confirmRows("k-1", "[{\"nome\":\"Ana\",\"cota\":60.5,"
        + "\"assina\":true},{\"nome\":\"Beto\"}]").then().statusCode(202);

    RunFact.IncidentResolutionRequested fact = (RunFact.IncidentResolutionRequested) runs
        .facts().get(0);
    assertEquals(
        List.of(Map.of("nome", "Ana", "cota", 60.5, "assina", true),
            Map.of("nome", "Beto")),
        fact.values().get("socios"));
  }

  @Test
  void theConfirmationTakesAListInACell() {
    storeTaskIncident();

    confirmRows("k-1", "[{\"nome\":[\"Ana\",2]}]").then().statusCode(202);

    RunFact.IncidentResolutionRequested fact = (RunFact.IncidentResolutionRequested) runs
        .facts().get(0);
    assertEquals(List.of(Map.of("nome", List.of("Ana", 2.0))),
        fact.values().get("socios"));
  }

  @Test
  void refusesTheRowsOutOfTheRules() {
    storeTaskIncident();
    String row = "{\"nome\":\"Ana\"}";
    String cells = IntStream.rangeClosed(0, StepField.MAX_GROUP_FIELDS)
        .mapToObj(index -> "\"c" + index + "\":1")
        .collect(Collectors.joining(",", "{", "}"));
    String manyRows = "[" + String.join(",",
        Collections.nCopies(StepField.MAX_ROWS + 1, row)) + "]";

    confirmRows("k-1", manyRows).then().statusCode(400).body("error.message",
        is("O grupo do campo socios aceita até 50 linhas."));
    for (String refused : List.of("[" + row + ",\"Beto\"]",
        "[\"Beto\"," + row + "]", "[{}]", "[" + cells + "]",
        "[{\"nome\":null}]", "[{\"nome\":[true]}]",
        "[{\"nome\":" + row + "}]")) {
      confirmRows("k-2", refused).then().statusCode(400).body("error.code",
          is("invalid_input"));
    }
    assertEquals(0, runs.facts().size());
  }

  @Test
  void anUnknownIncidentIsNotFound() {
    storeTaskIncident();

    given().header("Idempotency-Key", "k-1").contentType(ContentType.JSON)
        .body(RETRY).when()
        .post(RUNS + "/r-1/incidents/incident-9/resolutions").then()
        .statusCode(404).body("error.code", is("not_found"));
  }

  @Test
  void aListOfManyItemsIsRefused() {
    storeTaskIncident();
    StringBuilder items = new StringBuilder();
    for (int index = 0; index <= TaskForm.MAX_LIST_ITEMS; index++) {
      items.append(index == 0 ? "" : ",").append('"').append(index)
          .append('"');
    }

    post("k-1", "{\"kind\":\"confirm\",\"exit\":\"approved\","
        + "\"values\":{\"itens\":[" + items + "]}}").then().statusCode(400);
  }

  @Test
  void theFormOfTheIncidentShowsWhatAFileFieldAcceptsAndRefusesIt() {
    storeTaskIncident(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(
            new TaskForm.FormField("contrato", "Contrato",
                TaskForm.FieldType.FILE, false, List.of(), Optional.empty(),
                Optional.empty(), Optional.empty(), List.of(),
                Optional.of(new FileRules(List.of("pdf"), 1000))),
            new TaskForm.FormField("nota", "Nota", TaskForm.FieldType.TEXT,
                false, List.of())),
        Map.of()));

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].fields[0].type", is("file"))
        .body("items[0].fields[0].file.types", contains("pdf"))
        .body("items[0].fields[0].file.maxBytes", is(1000))
        .body("items[0].fields[1].file", nullValue());
  }

  @Test
  void theFormOfTheIncidentShowsTheCheckOfAField() {
    storeTaskIncident(new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(),
        List.of(new TaskForm.FormField("cnpj", "CNPJ", TaskForm.FieldType.TEXT,
            false, List.of(), Optional.empty(), Optional.empty(),
            Optional.empty(), List.of(), Optional.empty(),
            Optional.of(new FieldCheck("c-1", "/v1/{valor}", "não",
                FieldCheck.ALLOW)))),
        Map.of()));

    given().when().get(INCIDENTS).then().statusCode(200)
        .body("items[0].fields[0].check.connectionId", is("c-1"))
        .body("items[0].fields[0].check.message", is("não"));
  }
}
