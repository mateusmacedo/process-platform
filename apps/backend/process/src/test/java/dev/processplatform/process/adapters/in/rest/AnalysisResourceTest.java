package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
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
class AnalysisResourceTest extends ResourceTestBase {

  private static Map<String, Object> body(String document) {
    return Map.of("document", ProcessDocuments.toJson(document));
  }

  private String validations(String id) {
    return PROCESSES + "/" + id + "/validations";
  }

  private String comparisons(String id) {
    return PROCESSES + "/" + id + "/comparisons";
  }

  @Test
  void validatesTheDocumentInEditingWithoutSavingIt() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON).body(body(Documents.VALID))
        .post(validations(id)).then().statusCode(200)
        .body("issues", empty()).body("levels", empty());
    given().contentType(ContentType.JSON).body(body(Documents.INVALID))
        .post(validations(id)).then().statusCode(200)
        .body("issues.size()", greaterThan(0))
        .body("issues[0].key", notNullValue())
        .body("issues[0].code", notNullValue())
        .body("issues[0].severity", notNullValue())
        .body("issues[0].message", notNullValue());
    given().get(PROCESSES + "/" + id + "/draft").then()
        .body("revision.number", equalTo(1));
  }

  @Test
  void refusesToValidateABrokenDocument() {
    String id = createdId("Admissão");

    given().contentType(ContentType.JSON).body(Map.of("document", "texto"))
        .post(validations(id)).then().statusCode(400);
    given().contentType(ContentType.JSON).body(Map.of("other", 1))
        .post(validations(id)).then().statusCode(400);
  }

  @Test
  void answersNotFoundToValidateForAMissingProcess() {
    given().contentType(ContentType.JSON).body(body(Documents.VALID))
        .post(validations("p-9")).then().statusCode(404);
  }

  @Test
  void comparesTheDraftWithAVersion() {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    publish(id, first, "k-1").then().statusCode(201);
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + first + "\"").body(body(Documents.RENAMED))
        .put(PROCESSES + "/" + id + "/draft").then().statusCode(200);

    given().queryParam("from", "1").queryParam("to", "draft")
        .get(comparisons(id)).then().statusCode(200)
        .body("from", equalTo("1")).body("to", equalTo("draft"))
        .body("nodes.changed", hasSize(1))
        .body("nodes.changed[0].nodeId", equalTo("task-1"))
        .body("nodes.changed[0].fields", hasSize(1))
        .body("nodes.added", empty()).body("edges.changed", empty())
        .body("lanes.removed", empty());
  }

  @Test
  void refusesToCompareSidesThatAreNeitherTheDraftNorAVersion() {
    String id = createdId("Admissão");

    given().queryParam("from", "abc").queryParam("to", "draft")
        .get(comparisons(id)).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    given().queryParam("from", "4").queryParam("to", "draft")
        .get(comparisons(id)).then().statusCode(404);
    given().get(comparisons(id)).then().statusCode(400);
  }

  @Test
  void refusesAPersonWithoutThePermissionToRead() {
    String id = createdId("Admissão");
    grant(List.of());

    given().contentType(ContentType.JSON).body(body(Documents.VALID))
        .post(validations(id)).then().statusCode(403);
    given().queryParam("from", "draft").queryParam("to", "draft")
        .get(comparisons(id)).then().statusCode(403);
  }
}
