package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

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
class DraftResourceTest extends ResourceTestBase {

  private static String draft(String id) {
    return PROCESSES + "/" + id + "/draft";
  }

  private static Map<String, Object> body(String document) {
    return Map.of("document", ProcessDocuments.toJson(document));
  }

  @Test
  void readsTheCurrentRevisionWithTheDocumentAndTheEtag() {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);

    given().get(draft(id)).then().statusCode(200)
        .header("ETag", equalTo("\"" + revision + "\""))
        .body("revision.number", equalTo(1))
        .body("revision.author", equalTo("p-ana"))
        .body("revision.at", notNullValue())
        .body("document.version", equalTo(2))
        .body("document.graph.nodes", hasSize(3));
  }

  @Test
  void savesTheNextRevisionOverTheReadOne() {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);

    String second = given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + first + "\"")
        .body(body(Documents.RENAMED)).put(draft(id)).then().statusCode(200)
        .body("revision.number", equalTo(2))
        .body("revision.id", not(equalTo(first))).extract()
        .path("revision.id");

    given().get(draft(id)).then().header("ETag",
        equalTo("\"" + second + "\""));
  }

  @Test
  void requiresTheIfMatchToSaveTheDraft() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON).body(body(Documents.RENAMED))
        .put(draft(id)).then().statusCode(428)
        .body("error.code", equalTo("precondition_required"));
  }

  @Test
  void refusesARevisionThatIsNoLongerTheCurrentOne() {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + first + "\"")
        .body(body(Documents.RENAMED)).put(draft(id)).then().statusCode(200);

    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + first + "\"")
        .body(body(Documents.VALID)).put(draft(id)).then().statusCode(412)
        .body("error.code", equalTo("precondition_failed"));
  }

  @Test
  void refusesToSaveABrokenDocument() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .body(Map.of("document", "texto")).put(draft(id)).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .body(Map.of("other", 1)).put(draft(id)).then().statusCode(400);
  }

  @Test
  void answersNotFoundForAMissingProcess() {
    given().get(draft("p-9")).then().statusCode(404);
    given().contentType(ContentType.JSON).header("If-Match", "\"r\"")
        .body(body(Documents.VALID)).put(draft("p-9")).then().statusCode(404);
  }

  @Test
  void listsTheRevisionsNewestFirstWithTheirHash() {
    String id = createdId("Admissão");
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .body(body(Documents.RENAMED)).put(draft(id)).then().statusCode(200);

    given().get(draft(id) + "/revisions").then().statusCode(200)
        .body("items", hasSize(2)).body("items[0].number", equalTo(2))
        .body("items[1].number", equalTo(1))
        .body("items[0].hash", notNullValue());
  }

  @Test
  void refusesAPersonWhoCanOnlyRead() {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);
    grant(List.of("processes:read"));

    given().get(draft(id)).then().statusCode(200);
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"")
        .body(body(Documents.RENAMED)).put(draft(id)).then().statusCode(403);
  }
}
