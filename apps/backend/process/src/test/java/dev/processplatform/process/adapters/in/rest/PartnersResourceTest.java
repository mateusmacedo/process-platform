package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anEmptyMap;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.adapters.out.persistence.InMemoryPartners;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class PartnersResourceTest extends ResourceTestBase {

  static final String PARTNERS = WS + "/partners";
  private static final String ENTITY = "entity";
  private static final String ROLE = "role";
  private static final String CODE = "error.code";
  private static final String INVALID_INPUT = "invalid_input";

  @Inject
  InMemoryPartners partners;

  @BeforeEach
  void manageTheWorkspaceWithoutPartners() {
    partners.clear();
    List<String> managing = new ArrayList<>(ALL);
    managing.add("workspace:manage");
    grant(managing);
  }

  static Map<String, Object> partner(String type, String name) {
    Map<String, Object> body = new HashMap<>();
    body.put("type", type);
    body.put("name", name);
    return body;
  }

  static Map<String, Object> complete(String type, String name) {
    Map<String, Object> extensions = new HashMap<>();
    extensions.put("cnpj", "00.000.000/0001-00");
    extensions.put("filiais", 3);
    extensions.put("contatos", Arrays.asList("ana@example.com", null));
    Map<String, Object> body = partner(type, name);
    body.put("description", "Fornecedora de papel");
    body.put("extensionElements", extensions);
    return body;
  }

  static Response post(Map<String, Object> body) {
    return given().contentType(ContentType.JSON).body(body).post(PARTNERS);
  }

  static Response patch(String id, long revision, Map<String, Object> body) {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"").body(body)
        .patch(PARTNERS + "/" + id);
  }

  static Response delete(String id, long revision) {
    return given().header("If-Match", "\"" + revision + "\"")
        .delete(PARTNERS + "/" + id);
  }

  static String createdId(Map<String, Object> body) {
    return post(body).then().statusCode(201).extract().path("partnerId");
  }

  @Test
  void createsAPartnerAndReadsItBackEqual() {
    Response created = post(complete(ENTITY, " Acme "));
    String id = created.path("partnerId");

    created.then().statusCode(201).header("ETag", equalTo("\"1\""))
        .header("Location", endsWith("/v1/workspaces/w-1/partners/" + id))
        .body("workspaceId", equalTo("w-1")).body("type", equalTo(ENTITY))
        .body("name", equalTo("Acme"))
        .body("description", equalTo("Fornecedora de papel"))
        .body("extensionElements.cnpj", equalTo("00.000.000/0001-00"))
        .body("extensionElements.filiais", equalTo(3))
        .body("extensionElements.contatos",
            equalTo(Arrays.asList("ana@example.com", null)))
        .body("revision", equalTo(1));
    Response read = given().get(PARTNERS + "/" + id);
    read.then().statusCode(200).header("ETag", equalTo("\"1\""));
    Map<String, Object> expected = new HashMap<>(
        created.jsonPath().getMap("$"));
    expected.put("usedBy", List.of());
    assertEquals(expected, read.jsonPath().getMap("$"));
  }

  @Test
  void createsAPartnerOnlyWithTypeAndName() {
    post(partner(ROLE, "Banco")).then().statusCode(201)
        .body("type", equalTo(ROLE)).body("description", nullValue())
        .body("extensionElements", anEmptyMap());
  }

  @Test
  void listsThePartnersAndFiltersThemByType() {
    createdId(partner(ROLE, "Banco"));
    createdId(partner(ENTITY, "Zeta"));
    createdId(partner(ENTITY, "Acme"));

    given().get(PARTNERS).then().statusCode(200)
        .body("items.name", equalTo(List.of("Acme", "Zeta", "Banco")));
    given().queryParam("type", ENTITY).get(PARTNERS).then().statusCode(200)
        .body("items.name", equalTo(List.of("Acme", "Zeta")));
    given().queryParam("type", ROLE).get(PARTNERS).then().statusCode(200)
        .body("items.name", equalTo(List.of("Banco")));
    given().queryParam("type", "empresa").get(PARTNERS).then()
        .statusCode(400).body(CODE, equalTo(INVALID_INPUT));
  }

  @Test
  void changesTheNameAndTheDescriptionKeepingTheRest() {
    String id = createdId(complete(ENTITY, "Acme"));

    patch(id, 1, Map.of("name", "Acme Papéis", "description", "Gráfica"))
        .then().statusCode(200).header("ETag", equalTo("\"2\""))
        .body("name", equalTo("Acme Papéis"))
        .body("description", equalTo("Gráfica"))
        .body("type", equalTo(ENTITY))
        .body("extensionElements.filiais", equalTo(3))
        .body("revision", equalTo(2));
  }

  @Test
  void replacesTheExtensionsAsAWhole() {
    String id = createdId(complete(ENTITY, "Acme"));

    patch(id, 1, Map.of("extensionElements", Map.of("site", "acme.com")))
        .then().statusCode(200)
        .body("extensionElements", equalTo(Map.of("site", "acme.com")))
        .body("description", equalTo("Fornecedora de papel"));
  }

  @Test
  void clearsTheDescriptionAndTheExtensionsWithAnExplicitNull() {
    String id = createdId(complete(ENTITY, "Acme"));
    Map<String, Object> body = new HashMap<>();
    body.put("description", null);
    body.put("extensionElements", null);

    patch(id, 1, body).then().statusCode(200)
        .body("name", equalTo("Acme")).body("description", nullValue())
        .body("extensionElements", anEmptyMap());
  }

  @Test
  void removesThePartner() {
    String id = createdId(partner(ENTITY, "Acme"));

    delete(id, 1).then().statusCode(204);

    given().get(PARTNERS + "/" + id).then().statusCode(404)
        .body(CODE, equalTo("not_found"));
    given().get(PARTNERS).then().statusCode(200).body("items", hasSize(0));
  }

  @Test
  void refusesInvalidFields() {
    post(partner(ENTITY, " ")).then().statusCode(400)
        .body(CODE, equalTo(INVALID_INPUT));
    post(partner("empresa", "Acme")).then().statusCode(400)
        .body(CODE, equalTo(INVALID_INPUT));
    post(partner(ENTITY, "a".repeat(81))).then().statusCode(400)
        .body(CODE, equalTo(INVALID_INPUT));
  }

  @Test
  void refusesANameOfTheSameTypeOnCreationAndOnRename() {
    createdId(partner(ENTITY, "Acme"));
    String other = createdId(partner(ENTITY, "Zeta"));

    post(partner(ENTITY, " acme")).then().statusCode(409)
        .body(CODE, equalTo("conflict"));
    patch(other, 1, Map.of("name", "ACME")).then().statusCode(409)
        .body(CODE, equalTo("conflict"));
    post(partner(ROLE, "Acme")).then().statusCode(201);
  }

  @Test
  void refusesChangingTheTypeOfAPartner() {
    String id = createdId(partner(ENTITY, "Acme"));

    patch(id, 1, Map.of("type", ROLE)).then().statusCode(400)
        .body(CODE, equalTo(INVALID_INPUT));
  }

  @Test
  void requiresTheIfMatchToChangeOrRemove() {
    String path = PARTNERS + "/" + createdId(partner(ENTITY, "Acme"));

    given().contentType(ContentType.JSON).body(Map.of("name", "X"))
        .patch(path).then().statusCode(428)
        .body(CODE, equalTo("precondition_required"));
    given().delete(path).then().statusCode(428);
    given().header("If-Match", "\"abc\"").delete(path).then()
        .statusCode(400).body(CODE, equalTo(INVALID_INPUT))
        .body("error.message", containsString("revisão do parceiro"));
  }

  @Test
  void refusesAChangeOrRemovalOverAnOldRevision() {
    String id = createdId(partner(ENTITY, "Acme"));
    patch(id, 1, Map.of("name", "Acme Papéis")).then().statusCode(200);

    patch(id, 1, Map.of("name", "Outra")).then().statusCode(412)
        .body(CODE, equalTo("precondition_failed"));
    delete(id, 1).then().statusCode(412);
  }

  @Test
  void answersNotFoundForAMissingPartner() {
    patch("p-missing", 1, Map.of("name", "X")).then().statusCode(404)
        .body(CODE, equalTo("not_found"));
    delete("p-missing", 1).then().statusCode(404);
  }

  @Test
  void letsWhoDrawsProcessesReadButNotChangeThePartners() {
    String id = createdId(partner(ENTITY, "Acme"));
    grant(ALL);

    given().get(PARTNERS).then().statusCode(200).body("items", hasSize(1));
    given().get(PARTNERS + "/" + id).then().statusCode(200);
    post(partner(ENTITY, "Outra")).then().statusCode(403)
        .body(CODE, equalTo("forbidden"));
    patch(id, 1, Map.of("name", "X")).then().statusCode(403);
    delete(id, 1).then().statusCode(403);
  }

  @Test
  void refusesThePartnersToWhoNeitherReadsProcessesNorManages() {
    String id = createdId(partner(ENTITY, "Acme"));
    grant(List.of("processes:create"));

    given().get(PARTNERS).then().statusCode(403);
    given().get(PARTNERS + "/" + id).then().statusCode(403);
  }
}
