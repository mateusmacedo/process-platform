package dev.playground.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import dev.playground.process.adapters.out.rest.AccessClient;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class SimulationResourceTest extends ResourceTestBase {

  private static final String WITH_FIELDS = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Pedido","fields":[\
      {"id":"f-valor","label":"Valor","type":"number","required":true},\
      {"id":"f-tipo","label":"Tipo","type":"choice","options":["A","B"]}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-end","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static Map<String, Object> request(String document,
      Object input, Object answers) {
    return Map.of("document", ProcessDocuments.toJson(document), "input",
        input, "answers", answers);
  }

  private static Map<String, Object> complete(String step,
      Map<String, Object> values) {
    return Map.of("type", "complete", "step", step, "values", values, "note",
        "ok");
  }

  private ValidatableResponse simulate(String id, Object body) {
    return given().contentType(ContentType.JSON).body(body)
        .post(PROCESSES + "/" + id + "/simulations").then();
  }

  @Test
  void simulatesUpToTheFirstStepThatAsksForAPerson() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(), List.of()))
        .statusCode(200)
        .body("status", equalTo("running"))
        .body("finished", equalTo(false)).body("applied", equalTo(0))
        .body("trail.type", contains("process-started", "step-opened"))
        .body("trail[1].step", equalTo("task-1"))
        .body("trail[1].kind", equalTo("task"))
        .body("trail[1].waiting", equalTo("person"))
        .body("trail[1].token", notNullValue()).body("open", hasSize(1))
        .body("open[0].step", equalTo("task-1"))
        .body("open[0].state", equalTo("pending"))
        .body("open[0].resolution", equalTo("complete"))
        .body("open[0].fields", empty())
        .body("open[0].times.dueIn", nullValue())
        .body("states.start", equalTo("done"))
        .body("states.'task-1'", equalTo("active"))
        .body("takenExits", hasItem("start:out")).body("issues", empty());
  }

  @Test
  void writesTheAbsentPartsAsNullAndNotAsMissing() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(), List.of()))
        .statusCode(200).body("$", hasKey("outcome"))
        .body("outcome", nullValue());
  }

  @Test
  void replaysTheAnswersUpToTheEnd() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(),
        List.of(complete("task-1", Map.of()))))
        .statusCode(200).body("status", equalTo("completed"))
        .body("finished", equalTo(true)).body("applied", equalTo(1))
        .body("outcome.kind", equalTo("completed"))
        .body("outcome.label", equalTo("Concluído"))
        .body("open", empty())
        .body("trail.type", hasItem("step-resolved"))
        .body("trail.type[-1]", equalTo("process-finished"))
        .body("trail.find { it.type == 'step-resolved' }.by",
            equalTo("person"))
        .body("trail.find { it.type == 'step-resolved' }.note",
            equalTo("ok"))
        .body("states.end", equalTo("done"));
  }

  @Test
  void keepsTheRefusedAnswerOutOfTheCountAndReportsItAsAnIssue() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(),
        List.of(complete("task-1", Map.of()), complete("task-1", Map.of()))))
        .statusCode(200).body("applied", equalTo(1))
        .body("status", equalTo("completed"))
        .body("issues", hasSize(1))
        .body("issues[0].answer", equalTo(1))
        .body("issues[0].step", equalTo("task-1"))
        .body("issues[0].nodeId", equalTo("task-1"))
        .body("issues[0].code", notNullValue())
        .body("issues[0].message", notNullValue());
  }

  @Test
  void usesTheSamplesAndWritesTheNumbersWithoutTheDecimalPart() {
    String id = createdId("Admissão");
    Map<String, Object> samples = Map.of("task-1",
        Map.of("f-valor", 1500, "f-tipo", "B"));

    simulate(id, request(WITH_FIELDS, samples,
        List.of(complete("task-1", Map.of()))))
        .statusCode(200).body("applied", equalTo(1))
        .body("data.'task-1'.values.valor", equalTo(1500))
        .body("data.'task-1'.values.tipo", equalTo("B"))
        .body("data.'task-1'.note", equalTo("ok"))
        .body("issues", empty());
  }

  @Test
  void offersTheFieldsOfTheOpenStep() {
    String id = createdId("Admissão");

    simulate(id, request(WITH_FIELDS, Map.of(), List.of())).statusCode(200)
        .body("open[0].fields.id", contains("f-valor", "f-tipo"))
        .body("open[0].fields[0].type", equalTo("number"))
        .body("open[0].fields[0].required", equalTo(true))
        .body("open[0].fields[0].key", equalTo("valor"))
        .body("open[0].fields[0]", not(hasKey("options")))
        .body("open[0].fields[1].options", contains("A", "B"))
        .body("open[0].initialValues", equalTo(Map.of()));
  }

  @Test
  void reportsTheRefusalOfTheFieldsAsAnIssueOfTheAnswer() {
    String id = createdId("Admissão");

    simulate(id, request(WITH_FIELDS, Map.of(),
        List.of(complete("task-1", Map.of()))))
        .statusCode(200).body("applied", equalTo(0))
        .body("status", equalTo("running"))
        .body("issues[0].code", equalTo("missing-fields"))
        .body("issues[0].answer", equalTo(0))
        .body("issues[0].message", equalTo(
            "Preencha os campos obrigatórios: Valor."));
  }

  @Test
  void reportsTheDrawingThatDoesNotStartWithoutFailing() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.INVALID, Map.of(), List.of()))
        .statusCode(200).body("status", equalTo("not-started"))
        .body("finished", equalTo(false)).body("trail", empty())
        .body("open", empty()).body("issues[0].code", equalTo("missing-start"))
        .body("issues[0].step", nullValue())
        .body("issues[0].answer", nullValue());
  }

  @Test
  void acceptsARequestWithOnlyTheDocument() {
    String id = createdId("Admissão");

    simulate(id, Map.of("document", ProcessDocuments.toJson(Documents.VALID)))
        .statusCode(200).body("status", equalTo("running"));
  }

  @Test
  void doesNotSaveAnythingInTheProcess() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.RENAMED, Map.of(),
        List.of(complete("task-1", Map.of())))).statusCode(200);

    given().get(PROCESSES + "/" + id + "/draft").then().statusCode(200)
        .body("revision.number", equalTo(1));
  }

  @Test
  void refusesARequestThatIsNotShapedAsExpected() {
    String id = createdId("Admissão");

    simulate(id, Map.of("document", "texto")).statusCode(400);
    simulate(id, Map.of("other", 1)).statusCode(400);
    simulate(id, request(Documents.VALID, List.of(), List.of()))
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    simulate(id, request(Documents.VALID, Map.of(), Map.of()))
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    simulate(id, request(Documents.VALID, Map.of(),
        List.of(Map.of("type", "cancel", "step", "task-1"))))
        .statusCode(400).body("error.code", equalTo("invalid_input"))
        .body("error.message", equalTo(
            "O pedido de simulação não tem o formato esperado em answers[0].type."));
  }

  @Test
  void answersForbiddenWithoutThePermissionToRead() {
    String id = createdId("Admissão");
    grant(List.of("processes:create", "processes:update"));

    simulate(id, request(Documents.VALID, Map.of(), List.of()))
        .statusCode(403).body("error.code", equalTo("forbidden"));
  }

  @Test
  void answersNotFoundForAMissingProcess() {
    simulate("p-9", request(Documents.VALID, Map.of(), List.of()))
        .statusCode(404).body("error.code", equalTo("not_found"));
  }

  @Test
  void answersNotFoundForAProcessOfAnotherWorkspace() {
    String id = createdId("Admissão");
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana",
            List.of(new AccessClient.JoinedWorkspace("w-1", ALL),
                new AccessClient.JoinedWorkspace("w-2", ALL)))));

    given().contentType(ContentType.JSON)
        .body(request(Documents.VALID, Map.of(), List.of()))
        .post("/v1/workspaces/w-2/processes/" + id + "/simulations").then()
        .statusCode(404);
  }
}
