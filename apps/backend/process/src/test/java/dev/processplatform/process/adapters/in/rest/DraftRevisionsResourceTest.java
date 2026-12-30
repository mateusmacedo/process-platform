package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import jakarta.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import dev.processplatform.process.adapters.out.persistence.InMemoryPartners;

/** As revisões do rascunho: paginação, leitura, volta e comparação. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class DraftRevisionsResourceTest extends ResourceTestBase {

  private static final String ROUTE = "/v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions";

  @Inject
  InMemoryPartners partners;

  @BeforeEach
  void startWithoutPartners() {
    partners.clear();
  }

  private static String draft(String id) {
    return PROCESSES + "/" + id + "/draft";
  }

  private static String revisions(String id) {
    return draft(id) + "/revisions";
  }

  private String save(String id, String document) {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .body(Map.of("document", ProcessDocuments.toJson(document)))
        .put(draft(id)).then().statusCode(200).extract().path("revision.id");
  }

  private Response restore(String id, long number, String revision) {
    return given().header("If-Match", "\"" + revision + "\"")
        .post(revisions(id) + "/" + number + "/restore");
  }

  private String processWithTwoRevisions() {
    String id = createdId("Admissão");
    save(id, Documents.RENAMED);
    return id;
  }

  @Test
  void pagesTheRevisionsNewestFirst() {
    String id = processWithTwoRevisions();
    save(id, Documents.VALID);

    String cursor = given().queryParam("limit", 2).get(revisions(id)).then()
        .statusCode(200).body("items", hasSize(2))
        .body("items[0].number", equalTo(3))
        .body("items[1].number", equalTo(2))
        .body("nextCursor", notNullValue()).extract().path("nextCursor");

    given().queryParam("limit", 2).queryParam("cursor", cursor)
        .get(revisions(id)).then().statusCode(200).body("items", hasSize(1))
        .body("items[0].number", equalTo(1)).body("nextCursor", nullValue());
  }

  @Test
  void pagesByFiftyWhenNoLimitIsGiven() {
    String id = createdId("Admissão");
    for (int saved = 0; saved < 50; saved++) {
      save(id, saved % 2 == 0 ? Documents.RENAMED : Documents.VALID);
    }

    given().get(revisions(id)).then().statusCode(200)
        .body("items", hasSize(50)).body("nextCursor", notNullValue());
  }

  @Test
  void readsAnOldRevisionWithItsDocument() {
    String id = processWithTwoRevisions();

    given().get(revisions(id) + "/1").then().statusCode(200)
        .body("revision.number", equalTo(1))
        .body("revision.author", equalTo("p-ana"))
        .body("document.graph.nodes[1].data.label",
            equalTo("Primeira etapa"));
  }

  @Test
  void answersNotFoundForARevisionThatDoesNotExist() {
    String id = createdId("Admissão");

    given().get(revisions(id) + "/1").then().statusCode(200);
    given().get(revisions(id) + "/9").then().statusCode(404)
        .body("error.code", equalTo("not_found"));
    given().get("/v1/workspaces/w-2/processes/" + id + "/draft/revisions/1")
        .then().statusCode(403);
  }

  @Test
  void restoresARevisionAsANewOneAndKeepsTheHistory() {
    String id = processWithTwoRevisions();
    String current = draftRevisionOf(id);

    Response restored = restore(id, 1, current);

    restored.then().statusCode(200)
        .body("revision.number", equalTo(3))
        .body("revision.restoredFrom", equalTo(1))
        .body("revision.id", not(equalTo(current)))
        .body("document.graph.nodes[1].data.label",
            equalTo("Primeira etapa"));
    assertEquals("\"" + restored.path("revision.id") + "\"",
        restored.header("ETag"));
    given().get(revisions(id)).then().body("items", hasSize(3))
        .body("items[0].restoredFrom", equalTo(1))
        .body("items[1].restoredFrom", nullValue());
    given().get(revisions(id) + "/2").then().statusCode(200)
        .body("document.graph.nodes[1].data.label", equalTo("Triagem"));
  }

  @Test
  void requiresTheCurrentRevisionToRestore() {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    save(id, Documents.RENAMED);

    given().post(revisions(id) + "/1/restore").then().statusCode(428)
        .body("error.code", equalTo("precondition_required"));
    restore(id, 1, first).then().statusCode(412)
        .body("error.code", equalTo("precondition_failed"));
    given().get(revisions(id)).then().body("items", hasSize(2));
  }

  @Test
  void refusesTheSecondOfTwoRestoresOverTheSameRevision() {
    String id = processWithTwoRevisions();
    String current = draftRevisionOf(id);
    restore(id, 1, current).then().statusCode(200);

    restore(id, 1, current).then().statusCode(412);

    given().get(revisions(id)).then().body("items", hasSize(3));
  }

  @Test
  void repeatsTheRestoreWithoutANewRevisionOrDocument() {
    String id = processWithTwoRevisions();
    String current = draftRevisionOf(id);
    Response first = restore(id, 1, "k-restore", current);
    first.then().statusCode(200);
    int stored = drafts.size();

    Response repeated = restore(id, 1, "k-restore", current);

    repeated.then().statusCode(200);
    assertEquals(first.asString(), repeated.asString());
    assertEquals(first.header("ETag"), repeated.header("ETag"));
    assertEquals(stored, drafts.size());
    given().get(revisions(id)).then().body("items", hasSize(3));
  }

  @Test
  void refusesToRestoreWithoutTheKey() {
    String id = processWithTwoRevisions();
    String current = draftRevisionOf(id);

    given().noFiltersOfType(IdempotencyKeys.Header.class)
        .header("If-Match", "\"" + current + "\"")
        .post(revisions(id) + "/1/restore").then().statusCode(400);
  }

  @Test
  void answersNotFoundWhenRestoringARevisionThatDoesNotExist() {
    String id = createdId("Admissão");

    restore(id, 9, draftRevisionOf(id)).then().statusCode(404)
        .body("error.code", equalTo("not_found"));
  }

  @Test
  void letsOnlyWhoUpdatesRestore() {
    String id = processWithTwoRevisions();
    String current = draftRevisionOf(id);
    grant(List.of("processes:read"));

    given().get(revisions(id) + "/1").then().statusCode(200);
    restore(id, 1, current).then().statusCode(403);
    grant(List.of());
    given().get(revisions(id) + "/1").then().statusCode(403);
  }

  @Test
  void restoresARevisionThatCitesAPartnerThatIsGone() {
    grant(List.of("processes:read", "processes:create", "processes:update",
        "workspace:manage"));
    String company = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("entity", "Acme"));
    String role = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("role", "Fornecedor"));
    String id = createdId("Comprar");
    save(id, Documents.collaborating(company, role, "task-1"));
    save(id, Documents.VALID);
    PartnersResourceTest.delete(company, 1).then().statusCode(204);

    restore(id, 2, draftRevisionOf(id)).then().statusCode(200)
        .body("revision.restoredFrom", equalTo(2))
        .body("document", notNullValue());
  }

  @Test
  void comparesARevisionOfTheDraftWithAnother() {
    String id = processWithTwoRevisions();
    String comparisons = PROCESSES + "/" + id + "/comparisons";

    Map<String, Object> changed = comparison(comparisons, "r1", "draft");
    Map<String, Object> same = comparison(comparisons, "r2", "draft");

    assertNotEquals(same, changed);
    assertEquals(same, comparison(comparisons, "r1", "r1"));
  }

  @Test
  void refusesToCompareARevisionThatDoesNotExist() {
    String id = createdId("Admissão");

    given().queryParam("from", "r9").queryParam("to", "draft")
        .get(PROCESSES + "/" + id + "/comparisons").then().statusCode(404);
    given().queryParam("from", "rx").queryParam("to", "draft")
        .get(PROCESSES + "/" + id + "/comparisons").then().statusCode(400)
        .body("error.message", containsString("versão"));
  }

  @Test
  void answersThePageAndTheRevisionAsTheContractDeclares()
      throws IOException {
    String id = processWithTwoRevisions();
    OpenApiContract contract = OpenApiContract.versioned();

    conforms(contract, "GET " + ROUTE, given().queryParam("limit", 1)
        .get(revisions(id)));
    conforms(contract, "GET " + ROUTE + "/{number}",
        given().get(revisions(id) + "/1"));
    conforms(contract, "POST " + ROUTE + "/{number}/restore",
        restore(id, 1, draftRevisionOf(id)));
  }

  private Response restore(String id, long number, String key,
      String revision) {
    return given().header(IdempotencyKeys.HEADER, key)
        .header("If-Match", "\"" + revision + "\"")
        .post(revisions(id) + "/" + number + "/restore");
  }

  private static Map<String, Object> comparison(String route, String from,
      String to) {
    Map<String, Object> body = given().queryParam("from", from)
        .queryParam("to", to).get(route).then().statusCode(200).extract()
        .jsonPath().getMap("$");
    body.remove("from");
    body.remove("to");
    return body;
  }

  private static void conforms(OpenApiContract contract, String operation,
      Response response) throws IOException {
    assertEquals(200, response.statusCode(), operation);
    assertEquals(List.of(),
        contract.refusals(operation, 200, response.asString()), operation);
  }
}
