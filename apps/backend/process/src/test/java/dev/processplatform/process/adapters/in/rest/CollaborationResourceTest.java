package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import java.util.ArrayList;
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

/**
 * A colaboração do processo pelas rotas: gravar, reabrir, validar, publicar,
 * comparar e o uso dos parceiros que a publicação grava.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CollaborationResourceTest extends ResourceTestBase {

  private static final String CODE = "error.code";

  @Inject
  InMemoryPartners partners;

  @BeforeEach
  void manageTheWorkspaceWithoutPartners() {
    partners.clear();
    List<String> managing = new ArrayList<>(ALL);
    managing.add("workspace:manage");
    grant(managing);
  }

  private static String partnerId(String type, String name) {
    return PartnersResourceTest
        .createdId(PartnersResourceTest.partner(type, name));
  }

  private static Response partner(String id) {
    return given().get(PartnersResourceTest.PARTNERS + "/" + id);
  }

  private String processWith(String name, String document) {
    return create(name, document).then().statusCode(201).extract().path("id");
  }

  private String published(String name, String document) {
    String id = processWith(name, document);
    publish(id, draftRevisionOf(id), "k-" + id).then().statusCode(201);
    return id;
  }

  private static Response validate(String id, String document) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("document", ProcessDocuments.toJson(document)))
        .post(PROCESSES + "/" + id + "/validations");
  }

  @Test
  void savesReopensAndPublishesTheCollaborationAsItWasDrawn() {
    String document = Documents.collaborating(partnerId("entity", "Acme"),
        partnerId("role", "Fornecedor"), "task-1");

    String id = published("Comprar", document);

    given().get(PROCESSES + "/" + id + "/draft").then().statusCode(200)
        .body("document.declarations.collaboration.participants",
            hasSize(2))
        .body("document.declarations.collaboration.messageFlows[0].id",
            equalTo("mf-pedido"));
    given().get(PROCESSES + "/" + id + "/versions/1").then().statusCode(200)
        .body("document.declarations.collaboration.participants.id",
            contains("p-loja", "p-fornecedor"));
  }

  @Test
  void refusesAMemberTheCollaborationDoesNotHaveWithItsPath() {
    String document = Documents.collaborating("pe", "pr", "task-1")
        .replace("\"name\":\"Pedido\"", "\"messageRef\":\"msg\"");

    create("Comprar", document).then().statusCode(400)
        .body(CODE, equalTo("invalid_input"))
        .body("error.message", containsString(
            "declarations.collaboration.messageFlows[0].messageRef"));
  }

  @Test
  void showsTheProblemsOfTheCollaborationBeforePublishing() {
    String id = createdId("Comprar");

    validate(id, Documents.collaborating("sumiu", "sumiu", "start")).then()
        .statusCode(200)
        .body("issues.key", contains(
            "partner-unknown:p-fornecedor:partnerEntityRefs:sumiu",
            "partner-unknown:p-fornecedor:partnerRoleRefs:sumiu",
            "message-flow-end-not-allowed:mf-pedido:sourceRef"))
        .body("issues[2].itemId", equalTo("mf-pedido"))
        .body("issues[2].field", equalTo("sourceRef"))
        .body("issues[2].severity", equalTo("error"));
  }

  @Test
  void refusesToPublishAForbiddenFlow() {
    String id = processWith("Comprar",
        Documents.collaborating(partnerId("entity", "Acme"),
            partnerId("role", "Fornecedor"), "start"));

    publish(id, draftRevisionOf(id), "k-1").then().statusCode(422)
        .body(CODE, equalTo("invalid_graph")).body("error.issues.code",
            hasItems("message-flow-end-not-allowed"));
  }

  @Test
  void comparesTheParticipantsAndTheFlows() {
    String company = partnerId("entity", "Acme");
    String role = partnerId("role", "Fornecedor");
    String id = published("Comprar", Documents.VALID);
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .body(Map.of("document",
            ProcessDocuments
                .toJson(Documents.collaborating(company, role, "task-1"))))
        .put(PROCESSES + "/" + id + "/draft").then().statusCode(200);

    given().queryParam("from", "1").queryParam("to", "draft")
        .get(PROCESSES + "/" + id + "/comparisons").then().statusCode(200)
        .body("declarations.added.declarationId",
            contains("p-loja", "p-fornecedor", "mf-pedido"))
        .body("declarations.added.kindLabel",
            contains("Participante", "Participante", "Fluxo de mensagem"))
        .body("declarations.added.name",
            contains("Loja", "Fornecedor", "Pedido"));
  }

  @Test
  void saysInWhichProcessesAPartnerIsUsed() {
    String company = partnerId("entity", "Acme");
    String role = partnerId("role", "Fornecedor");
    String unused = partnerId("entity", "Zeta");
    String selling = published("Vender",
        Documents.collaborating(company, role, "task-1"));
    String buying = published("Comprar",
        Documents.collaborating(company, role, "task-1"));

    partner(company).then().statusCode(200)
        .body("usedBy.processId", contains(buying, selling))
        .body("usedBy.name", contains("Comprar", "Vender"))
        .body("usedBy.versions", contains(List.of(1), List.of(1)));
    partner(role).then().body("usedBy", hasSize(2));
    partner(unused).then().statusCode(200).body("usedBy", empty());
    given().get(PartnersResourceTest.PARTNERS).then().statusCode(200)
        .body("items[0].usedBy", nullValue());
  }

  @Test
  void refusesToRemoveThePartnerAPublishedVersionCites() {
    String company = partnerId("entity", "Acme");
    published("Comprar", Documents.collaborating(company,
        partnerId("role", "Fornecedor"), "task-1"));

    PartnersResourceTest.delete(company, 1).then().statusCode(409)
        .body(CODE, equalTo("partner_in_use"))
        .body("error.message", containsString("\"Comprar\""));
    partner(company).then().statusCode(200);
  }

  @Test
  void aDraftDoesNotHoldThePartner() {
    String company = partnerId("entity", "Acme");
    processWith("Comprar", Documents.collaborating(company,
        partnerId("role", "Fornecedor"), "task-1"));

    PartnersResourceTest.delete(company, 1).then().statusCode(204);
  }
}
