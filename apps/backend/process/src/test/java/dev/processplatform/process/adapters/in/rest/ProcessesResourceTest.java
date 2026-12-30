package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ProcessesResourceTest extends ResourceTestBase {

  private static String process(String id) {
    return PROCESSES + "/" + id;
  }

  @Test
  void createsTheProcessWithItsFirstDraftRevision() {
    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Admissão", "description", "Fluxo", "document",
            ProcessDocuments.toJson(Documents.VALID)))
        .post(PROCESSES).then().statusCode(201)
        .header("ETag", equalTo("\"1\""))
        .header("Location", containsString("/v1/workspaces/w-1/processes/"))
        .body("name", equalTo("Admissão"))
        .body("description", equalTo("Fluxo"))
        .body("archived", equalTo(false))
        .body("draftRevision.number", equalTo(1))
        .body("draftRevision.id", notNullValue())
        .body("lastVersion", nullValue()).body("revision", equalTo(1))
        .body("updatedAt", notNullValue());
  }

  @Test
  void refusesAProcessWithoutTheDocument() {
    given().contentType(ContentType.JSON).body(Map.of("name", "Admissão"))
        .post(PROCESSES).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesADocumentThatIsNotAnEditorDocument() {
    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Admissão", "document", "texto")).post(PROCESSES)
        .then().statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesABlankName() {
    create("  ", Documents.VALID).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesANameAnotherProcessAlreadyHas() {
    createdId("Admissão");

    create("admissão", Documents.VALID).then().statusCode(409)
        .body("error.code", equalTo("name_taken"));
  }

  @Test
  void listsTheProcessesByNameInPages() {
    createdId("Beta");
    createdId("Alfa");
    createdId("Gama");

    String cursor = given().get(PROCESSES).then().statusCode(200)
        .body("items", hasSize(2)).body("items[0].name", equalTo("Alfa"))
        .body("items[0].revision", equalTo(1)).extract().path("nextCursor");
    given().queryParam("cursor", cursor).get(PROCESSES).then()
        .statusCode(200).body("items", hasSize(1))
        .body("items[0].name", equalTo("Gama"))
        .body("nextCursor", nullValue());
  }

  @Test
  void listsTheArchivedProcessesOnRequest() {
    String id = createdId("Admissão");
    given().header("If-Match", "\"1\"").post(process(id) + "/archive").then()
        .statusCode(200);

    given().queryParam("archived", true).get(PROCESSES).then()
        .statusCode(200).body("items[0].archived", equalTo(true));
    given().get(PROCESSES).then().statusCode(200).body("items", empty());
  }

  @Test
  void viewsTheProcessWithTheRevisionInTheEtag() {
    String id = createdId("Admissão");

    given().get(process(id)).then().statusCode(200)
        .header("ETag", equalTo("\"1\"")).body("id", equalTo(id));
  }

  @Test
  void hidesAProcessThatDoesNotExist() {
    given().get(process("p-9")).then().statusCode(404).body("error.code",
        equalTo("not_found"));
  }

  @Test
  void refusesAPersonWithoutThePermission() {
    grant(List.of());

    given().get(PROCESSES).then().statusCode(403).body("error.code",
        equalTo("forbidden"));
    create("Admissão", Documents.VALID).then().statusCode(403);
  }

  @Test
  void hidesTheProcessesOfAnotherWorkspace() {
    String id = createdId("Admissão");

    given().get("/v1/workspaces/w-2/processes/" + id).then().statusCode(403);
  }

  @Test
  void renamesAndDescribesOverTheReadRevision() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON).header("If-Match", "\"1\"")
        .body(Map.of("name", "Contratação", "description", "Novo"))
        .patch(process(id)).then().statusCode(200)
        .header("ETag", equalTo("\"2\"")).body("name", equalTo("Contratação"))
        .body("description", equalTo("Novo")).body("revision", equalTo(2));
  }

  @Test
  void requiresTheIfMatchToChangeTheProcess() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON).body(Map.of("name", "Outro"))
        .patch(process(id)).then().statusCode(428)
        .body("error.code", equalTo("precondition_required"));
  }

  @Test
  void refusesAChangeOverAStaleRevision() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON).header("If-Match", "\"7\"")
        .body(Map.of("name", "Outro")).patch(process(id)).then()
        .statusCode(412).body("error.code", equalTo("precondition_failed"));
  }

  @Test
  void refusesAChangeToANameInUse() {
    createdId("Admissão");
    String other = createdId("Contratação");

    given().contentType(ContentType.JSON).header("If-Match", "\"1\"")
        .body(Map.of("name", "admissão")).patch(process(other)).then()
        .statusCode(409).body("error.code", equalTo("name_taken"));
  }

  @Test
  void archivesAndRestoresTheProcess() {
    String id = createdId("Admissão");

    given().header("If-Match", "\"1\"").post(process(id) + "/archive").then()
        .statusCode(200).header("ETag", equalTo("\"2\""))
        .body("archived", equalTo(true));
    given().header("If-Match", "\"2\"").post(process(id) + "/restore").then()
        .statusCode(200).body("archived", equalTo(false));
  }

  @Test
  void requiresTheIfMatchToArchive() {
    String id = createdId("Admissão");

    given().post(process(id) + "/archive").then().statusCode(428);
    given().post(process(id) + "/restore").then().statusCode(428);
  }

  @Test
  void duplicatesTheProcessWithTheCopyName() {
    String id = createdId("Admissão");

    given().header("Idempotency-Key", "k-1")
        .post(process(id) + "/duplicates").then().statusCode(201)
        .body("name", equalTo("Admissão (cópia)"))
        .body("id", not(equalTo(id)))
        .header("Location", containsString("/processes/"));
  }

  @Test
  void answersARepeatedDuplicationWithTheFirstCopy() {
    String id = createdId("Admissão");
    String first = given().header("Idempotency-Key", "k-1")
        .post(process(id) + "/duplicates").then().statusCode(201).extract()
        .path("id");

    given().header("Idempotency-Key", "k-1")
        .post(process(id) + "/duplicates").then().statusCode(201)
        .body("id", equalTo(first));
    given().get(PROCESSES).then().body("items", hasSize(2));
  }

  @Test
  void refusesTheSameKeyForAnotherProcess() {
    String id = createdId("Admissão");
    String other = createdId("Contratação");
    given().header("Idempotency-Key", "k-1")
        .post(process(id) + "/duplicates").then().statusCode(201);

    given().header("Idempotency-Key", "k-1")
        .post(process(other) + "/duplicates").then().statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
  }

  @Test
  void requiresTheIdempotencyKeyToDuplicate() {
    String id = createdId("Admissão");

    given().noFiltersOfType(IdempotencyKeys.Header.class)
        .post(process(id) + "/duplicates").then().statusCode(400);
  }
}
