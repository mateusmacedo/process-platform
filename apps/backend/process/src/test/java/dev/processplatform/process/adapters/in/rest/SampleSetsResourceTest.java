package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;

import dev.processplatform.tracing.fixtures.MeasureLines;

/** Os conjuntos de dados de exemplo da simulação. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class SampleSetsResourceTest extends ResourceTestBase {

  private static final String ROUTE = "/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets";
  private static final String SENTINEL = "Fulana-de-Tal-000.111.222-33";
  private static final int MAX_BYTES = 64 * 1024;

  private static String sets(String processId) {
    return PROCESSES + "/" + processId + "/sample-sets";
  }

  private static Map<String, Object> answer(String value) {
    return Map.of("type", "complete", "step", "task-1", "values",
        Map.of("field", value), "note", "ok");
  }

  private static Map<String, Object> sample(String name) {
    return sample(name, SENTINEL);
  }

  private static Map<String, Object> sample(String name, String value) {
    return Map.of("name", name, "input", Map.of(), "answers",
        List.of(answer(value)));
  }

  private static Response create(String processId, Object body) {
    return given().contentType(ContentType.JSON).body(body)
        .post(sets(processId));
  }

  private static String createdSet(String processId, String name) {
    return create(processId, sample(name)).then().statusCode(201).extract()
        .path("sampleSetId");
  }

  private static String etagOf(String processId, String setId) {
    return given().get(sets(processId) + "/" + setId).then().statusCode(200)
        .extract().header("ETag");
  }

  private static ValidatableResponse replace(String processId, String setId,
      String etag, Object body) {
    return given().contentType(ContentType.JSON).header("If-Match", etag)
        .body(body).put(sets(processId) + "/" + setId).then();
  }

  private static ValidatableResponse remove(String processId, String setId,
      String etag) {
    return given().header("If-Match", etag)
        .delete(sets(processId) + "/" + setId).then();
  }

  @Test
  void keepsTheSetAndListsItWithoutTheValues() {
    String process = createdId("Admissão");

    String set = createdSet(process, "Caminho feliz");

    given().get(sets(process)).then().statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].sampleSetId", equalTo(set))
        .body("items[0].name", equalTo("Caminho feliz"))
        .body("items[0].author", equalTo("p-ana"))
        .body("items[0].revision", notNullValue())
        .body("items[0].input", nullValue())
        .body("items[0].start", nullValue())
        .body("items[0].answers", nullValue());
    assertFalse(given().get(sets(process)).asString().contains(SENTINEL));
  }

  @Test
  void expiresNinetyDaysAfterTheLastWrite() {
    String process = createdId("Admissão");
    createdSet(process, "Caminho feliz");

    Response listed = given().get(sets(process));

    Instant updated = Instant.parse(listed.path("items[0].updatedAt"));
    assertEquals(updated.plus(Duration.ofDays(90)),
        Instant.parse(listed.path("items[0].expiresAt")));
  }

  @Test
  void readsTheValuesOfOneSet() {
    String process = createdId("Admissão");
    String set = createdSet(process, "Caminho feliz");

    given().get(sets(process) + "/" + set).then().statusCode(200)
        .header("ETag", notNullValue())
        .body("answers", hasSize(1))
        .body("answers[0].values.field", equalTo(SENTINEL));
  }

  @Test
  void replacesTheSetOverTheReadRevision() {
    String process = createdId("Admissão");
    String set = createdSet(process, "Caminho feliz");
    String etag = etagOf(process, set);

    replace(process, set, etag, sample("Caminho triste", "outro"))
        .statusCode(200).header("ETag", not(equalTo(etag)));

    given().get(sets(process) + "/" + set).then()
        .body("name", equalTo("Caminho triste"))
        .body("answers[0].values.field", equalTo("outro"));
    replace(process, set, etag, sample("Terceiro")).statusCode(412);
  }

  @Test
  void removesTheSetOverTheReadRevisionAndFreesTheName() {
    String process = createdId("Admissão");
    String set = createdSet(process, "Caminho feliz");

    remove(process, set, "\"99\"").statusCode(412);
    remove(process, set, etagOf(process, set)).statusCode(204);

    given().get(sets(process) + "/" + set).then().statusCode(404)
        .body("error.code", equalTo("not_found"));
    createdSet(process, "Caminho feliz");
  }

  @Test
  void requiresTheIfMatchToReplaceAndRemove() {
    String process = createdId("Admissão");
    String set = createdSet(process, "Caminho feliz");

    given().contentType(ContentType.JSON).body(sample("Outro"))
        .put(sets(process) + "/" + set).then().statusCode(428);
    given().delete(sets(process) + "/" + set).then().statusCode(428);
  }

  @Test
  void refusesANameAlreadyUsedInTheProcess() {
    String process = createdId("Admissão");
    String other = createdId("Contratação");
    createdSet(process, "Caminho feliz");
    String second = createdSet(process, "Segundo");

    create(process, sample("Caminho feliz")).then().statusCode(409)
        .body("error.code", equalTo("sample_set_name_taken"));
    replace(process, second, etagOf(process, second),
        sample("Caminho feliz")).statusCode(409)
        .body("error.code", equalTo("sample_set_name_taken"));
    createdSet(other, "Caminho feliz");
  }

  @Test
  void acceptsNamesFromOneToEightyCharacters() {
    String process = createdId("Admissão");

    createdSet(process, "a");
    createdSet(process, "b".repeat(80));
    for (String refused : List.of("", "   ", "c".repeat(81))) {
      create(process, sample(refused)).then().statusCode(400)
          .body("error.code", equalTo("invalid_input"));
    }
  }

  @Test
  void acceptsTwoHundredAnswersAndRefusesOneMore() {
    String process = createdId("Admissão");

    create(process, Map.of("name", "Cheio", "input", Map.of(), "answers",
        Collections.nCopies(200, answer("v")))).then().statusCode(201);
    create(process, Map.of("name", "Demais", "input", Map.of(), "answers",
        Collections.nCopies(201, answer("v")))).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesASetLargerThanTheLimit() {
    String process = createdId("Admissão");

    create(process, sample("Grande", "v".repeat(MAX_BYTES - 1024))).then()
        .statusCode(201);
    create(process, sample("Maior", "v".repeat(MAX_BYTES))).then()
        .statusCode(413)
        .body("error.code", equalTo("sample_set_too_large"));
  }

  @Test
  void refusesAnAnswerTheSimulationCannotRead() {
    String process = createdId("Admissão");

    create(process, Map.of("name", "Torto", "input", Map.of(), "answers",
        List.of(Map.of("type", "inventado", "step", "task-1")))).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void keepsAtMostTwentySetsInAProcess() {
    String process = createdId("Admissão");
    for (int created = 1; created < 20; created++) {
      createdSet(process, "Conjunto " + created);
    }
    String last = createdSet(process, "Conjunto 20");

    create(process, sample("Conjunto 21")).then().statusCode(409)
        .body("error.code", equalTo("sample_set_limit_reached"));
    remove(process, last, etagOf(process, last)).statusCode(204);
    createdSet(process, "Conjunto 21");
  }

  @Test
  void answersNotFoundForTheSetOfAnotherProcessOrWorkspace() {
    String process = createdId("Admissão");
    String other = createdId("Contratação");
    String set = createdSet(process, "Caminho feliz");
    String etag = etagOf(process, set);

    given().get(sets(other) + "/" + set).then().statusCode(404)
        .body("error.code", equalTo("not_found"));
    replace(other, set, etag, sample("Outro")).statusCode(404);
    remove(other, set, etag).statusCode(404);
    given().get(sets("p-9")).then().statusCode(404);
    given().get("/v1/workspaces/w-2/processes/" + process + "/sample-sets/"
        + set).then().statusCode(403);
  }

  @Test
  void asksForTheUpdatePermissionEvenToRead() {
    String process = createdId("Admissão");
    String set = createdSet(process, "Caminho feliz");
    String etag = etagOf(process, set);
    grant(List.of("processes:read"));

    given().get(sets(process)).then().statusCode(403);
    given().get(sets(process) + "/" + set).then().statusCode(403);
    create(process, sample("Outro")).then().statusCode(403);
    replace(process, set, etag, sample("Outro")).statusCode(403);
    remove(process, set, etag).statusCode(403);
  }

  @Test
  void repeatsEachWriteWithoutASecondEffectAndRefusesTheKeyForAnother() {
    String process = createdId("Admissão");
    String creation = "k-" + UUID.randomUUID();
    Response first = keyed(creation).body(sample("Um")).post(sets(process));
    first.then().statusCode(201);

    Response repeated = keyed(creation).body(sample("Um")).post(sets(process));

    assertEquals(201, repeated.statusCode());
    assertEquals(first.asString(), repeated.asString());
    keyed(creation).body(sample("Dois")).post(sets(process)).then()
        .statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
    given().get(sets(process)).then().body("items", hasSize(1));

    String set = first.path("sampleSetId");
    String etag = etagOf(process, set);
    String change = "k-" + UUID.randomUUID();
    Response changed = keyed(change).header("If-Match", etag)
        .body(sample("Novo")).put(sets(process) + "/" + set);
    Response changedAgain = keyed(change).header("If-Match", etag)
        .body(sample("Novo")).put(sets(process) + "/" + set);
    changed.then().statusCode(200);
    assertEquals(changed.asString(), changedAgain.asString());
    assertEquals(changed.header("ETag"), changedAgain.header("ETag"));

    String removal = "k-" + UUID.randomUUID();
    String latest = etagOf(process, set);
    keyed(removal).header("If-Match", latest)
        .delete(sets(process) + "/" + set).then().statusCode(204);
    keyed(removal).header("If-Match", latest)
        .delete(sets(process) + "/" + set).then().statusCode(204);
  }

  @Test
  void refusesEachWriteWithoutTheKey() {
    String process = createdId("Admissão");
    String set = createdSet(process, "Caminho feliz");
    String etag = etagOf(process, set);

    unkeyed().body(sample("Outro")).post(sets(process)).then()
        .statusCode(400);
    unkeyed().header("If-Match", etag).body(sample("Outro"))
        .put(sets(process) + "/" + set).then().statusCode(400);
    unkeyed().header("If-Match", etag).delete(sets(process) + "/" + set)
        .then().statusCode(400);
  }

  @Test
  void keepsTheNameAndTheValuesOutOfTheLogAndTheMeasures() {
    String process = createdId("Admissão");
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      String set = create(process, sample("Nome-" + SENTINEL)).then()
          .statusCode(201).extract().path("sampleSetId");
      String etag = etagOf(process, set);
      replace(process, set, etag, sample("Nome-" + SENTINEL)).statusCode(200);
      create(process, sample("Nome-" + SENTINEL)).then().statusCode(409);
      remove(process, set, etagOf(process, set)).statusCode(204);

      assertTrue(log.text().contains("Sample set saved"), log.text());
      assertTrue(log.text().contains("Sample set removed"), log.text());
      assertFalse(log.text().contains(SENTINEL), log.text());
      for (String metric : List.of("RequestRefusals", "ReplayedRequests")) {
        measures.of(metric)
            .forEach(line -> assertFalse(line.contains(SENTINEL), line));
      }
    } finally {
      log.stop();
    }
  }

  @Test
  void simulationIgnoresTheAnswerOfAFieldThatNoLongerExists() {
    String process = createdId("Admissão");

    given().contentType(ContentType.JSON)
        .body(Map.of("document", ProcessDocuments.toJson(Documents.VALID),
            "input", Map.of(), "answers", List.of(answer(SENTINEL))))
        .post(PROCESSES + "/" + process + "/simulations").then()
        .statusCode(200).body("applied", equalTo(1))
        .body("finished", equalTo(true));
  }

  @Test
  void answersAsTheContractDeclares() throws IOException {
    String process = createdId("Admissão");
    OpenApiContract contract = OpenApiContract.versioned();

    Response created = create(process, sample("Caminho feliz"));
    conforms(contract, "POST " + ROUTE, 201, created);
    String set = created.path("sampleSetId");
    conforms(contract, "GET " + ROUTE, 200, given().get(sets(process)));
    Response read = given().get(sets(process) + "/" + set);
    conforms(contract, "GET " + ROUTE + "/{sampleSetId}", 200, read);
    conforms(contract, "PUT " + ROUTE + "/{sampleSetId}", 200,
        given().contentType(ContentType.JSON)
            .header("If-Match", read.header("ETag")).body(sample("Outro"))
            .put(sets(process) + "/" + set));
    assertTrue(contract.declares("DELETE " + ROUTE + "/{sampleSetId}", 204));
  }

  private static io.restassured.specification.RequestSpecification keyed(
      String key) {
    return given().header(IdempotencyKeys.HEADER, key)
        .contentType(ContentType.JSON);
  }

  private static io.restassured.specification.RequestSpecification unkeyed() {
    return given().noFiltersOfType(IdempotencyKeys.Header.class)
        .contentType(ContentType.JSON);
  }

  private static void conforms(OpenApiContract contract, String operation,
      int status, Response response) throws IOException {
    assertEquals(status, response.statusCode(), operation);
    List<String> refusals = contract.refusals(operation, status,
        response.asString());
    assertTrue(refusals.isEmpty(), () -> operation + ": " + refusals);
  }
}
