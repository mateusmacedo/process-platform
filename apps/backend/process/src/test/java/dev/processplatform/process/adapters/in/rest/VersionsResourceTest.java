package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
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
class VersionsResourceTest extends ResourceTestBase {

  private static String versions(String id) {
    return PROCESSES + "/" + id + "/versions";
  }

  private void saveDraft(String id, String revision, String document) {
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"")
        .body(Map.of("document", ProcessDocuments.toJson(document)))
        .put(PROCESSES + "/" + id + "/draft").then().statusCode(200);
  }

  @Test
  void publishesTheCurrentRevisionAsTheFirstVersion() {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);

    publish(id, revision, "k-1").then().statusCode(201)
        .header("Location", endsWith("/processes/" + id + "/versions/1"))
        .body("number", equalTo(1)).body("sourceRevision", equalTo(revision))
        .body("active", equalTo(true)).body("hash", notNullValue())
        .body("author", equalTo("p-ana")).body("at", notNullValue())
        .body("semantics", equalTo(6));
    given().get(PROCESSES + "/" + id).then().body("lastVersion", equalTo(1));
  }

  @Test
  void answersARepeatedPublicationWithTheFirstVersion() {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);
    publish(id, revision, "k-1").then().statusCode(201);

    publish(id, revision, "k-1").then().statusCode(201).body("number",
        equalTo(1));
    given().get(versions(id)).then().body("items", hasSize(1));
  }

  @Test
  void refusesTheSameKeyForAnotherProcess() {
    String id = createdId("Admissão");
    String other = createdId("Contratação");
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    publish(other, draftRevisionOf(other), "k-1").then().statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
  }

  @Test
  void refusesARevisionThatAlreadyBecameAVersion() {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);
    publish(id, revision, "k-1").then().statusCode(201);

    publish(id, revision, "k-2").then().statusCode(409).body("error.code",
        equalTo("revision_already_published"));
    given().get(versions(id)).then().body("items", hasSize(1));
  }

  @Test
  void refusesAStaleRevision() {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    saveDraft(id, first, Documents.RENAMED);

    publish(id, first, "k-1").then().statusCode(412).body("error.code",
        equalTo("precondition_failed"));
  }

  @Test
  void requiresTheIfMatchAndTheKey() {
    String id = createdId("Admissão");

    given().header("Idempotency-Key", "k-1").post(versions(id)).then()
        .statusCode(428);
    given().noFiltersOfType(IdempotencyKeys.Header.class)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .post(versions(id)).then().statusCode(400);
  }

  @Test
  void refusesAGraphWithErrorsAndListsTheProblems() {
    String id = create("Solta", Documents.INVALID).then().statusCode(201)
        .extract().path("id");

    publish(id, draftRevisionOf(id), "k-1").then().statusCode(422)
        .body("error.code", equalTo("invalid_graph"))
        .body("error.message", notNullValue())
        .body("error.requestId", notNullValue())
        .body("error.issues.size()", greaterThan(0))
        .body("error.issues[0].code", notNullValue())
        .body("error.issues[0].severity", notNullValue());
    given().get(versions(id)).then().body("items", hasSize(0));
  }

  @Test
  void answersNotFoundForAMissingProcess() {
    publish("p-9", "r-1", "k-1").then().statusCode(404);
    given().get(versions("p-9")).then().statusCode(404);
  }

  @Test
  void listsAndReadsTheVersionsOfTheProcess() {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    publish(id, first, "k-1").then().statusCode(201);
    saveDraft(id, first, Documents.RENAMED);
    publish(id, draftRevisionOf(id), "k-2").then().statusCode(201)
        .body("number", equalTo(2));

    given().get(versions(id)).then().statusCode(200)
        .body("items", hasSize(2)).body("items[0].number", equalTo(2))
        .body("items[1].sourceRevision", equalTo(first))
        .body("items[1].semantics", equalTo(6));
    given().get(versions(id) + "/1").then().statusCode(200)
        .body("number", equalTo(1)).body("semantics", equalTo(6))
        .body("processName", equalTo("Admissão"))
        .body("document.graph.nodes", hasSize(3))
        .body("document.graph.nodes[1].data.label",
            equalTo("Primeira etapa"));
    given().get(versions(id) + "/2").then().body(
        "document.graph.nodes[1].data.label", equalTo("Triagem"));
  }

  @Test
  void saysTheOperationInForceInEachBlockOfTheVersion() {
    String id = createdId("Cobrança");
    saveDraft(id, draftRevisionOf(id), Documents.WITH_OPERATIONS);
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    given().get(versions(id) + "/1").then().statusCode(200)
        .body("operations.nodeId", equalTo(List.of("first", "second")))
        .body("operations.interfaceRef",
            equalTo(List.of("platform.messages.v1", "pedidos")))
        .body("operations.operationRef",
            equalTo(List.of("platform.message.pago.v1", "receber")))
        .body("operations.chosen", equalTo(List.of(false, true)))
        .body("operations[0].path", hasSize(0))
        .body("operations[0].definitionId", nullValue());
  }

  @Test
  void answersNotFoundForAVersionThatDoesNotExist() {
    String id = createdId("Admissão");

    given().get(versions(id) + "/3").then().statusCode(404);
    given().post(versions(id) + "/3/deactivation").then().statusCode(404);
    given().get(versions(id) + "/0").then().statusCode(400);
  }

  /** O {@code run-worker} lê a versão com o id do pedido que ele atende. */
  @Test
  void answersARefusalWithTheRequestIdItReceived() {
    String id = createdId("Admissão");

    given().header("X-Request-Id", "run-worker.req-1")
        .get(versions(id) + "/3").then().statusCode(404)
        .body("error.requestId", equalTo("run-worker.req-1"));
    given().header("X-Request-Id", "fora do formato")
        .get(versions(id) + "/3").then().statusCode(404)
        .body("error.requestId", not(equalTo("fora do formato")));
  }

  @Test
  void deactivatesTheVersionAndKeepsItReadable() {
    String id = createdId("Admissão");
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    given().post(versions(id) + "/1/deactivation").then().statusCode(204);
    given().post(versions(id) + "/1/deactivation").then().statusCode(204);

    given().get(versions(id)).then().body("items[0].active", equalTo(false));
    given().get(versions(id) + "/1").then().statusCode(200)
        .body("active", equalTo(false))
        .body("document.version", equalTo(2));
  }

  @Test
  void refusesToPublishAPersonWithoutThePermission() {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);
    publish(id, revision, "k-1").then().statusCode(201);
    grant(List.of("processes:read", "processes:update"));

    publish(id, revision, "k-2").then().statusCode(403);
    given().post(versions(id) + "/1/deactivation").then().statusCode(403);
    given().get(versions(id)).then().statusCode(200);
    given().get(versions(id) + "/1").then().statusCode(200)
        .body("hash", containsString(""));
  }
}
