package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.integration.CapturedLog;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

/**
 * A API de integrações de entrada: o segredo sai uma vez, a repetição não o
 * devolve, a alteração pede a revisão lida e o provedor de identidade fora do
 * ar
 * vira 503 sem detalhe.
 */
@QuarkusTest
@TestSecurity(user = "p-1")
@OidcSecurity(claims = {
    @Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class InboundIntegrationsResourceTest extends ResourceTestBase {

  private static final String INBOUND = WS + "/inbound-integrations";
  private static final String SCOPE = "process-platform-services/integrations.ingest";

  @Inject
  InMemoryInboundStore inbound;

  @BeforeEach
  void startWithNoIntegrations() {
    inbound.clear();
  }

  @Test
  void createsACardIntegrationAndReturnsTheSecretAndTokenUrlOnce() {
    Response created = createCard("Entrada de pedidos", "in-key-1");

    created.then().statusCode(201)
        .header("Location", startsWith(INBOUND + "/"))
        .header("ETag", "\"1\"")
        .body("name", is("Entrada de pedidos"))
        .body("kind", is("CREATE_CARD"))
        .body("target.boardId", is("quadro-1"))
        .body("target.columnId", is("coluna-1"))
        .body("enabled", is(true))
        .body("removalPending", is(false))
        .body("clientId", startsWith("client-"))
        .body("scope", is(SCOPE))
        .body("eventsPath", endsWith("/events"))
        .body("clientSecret", startsWith("secret-client-"))
        .body("tokenUrl", endsWith("/cognito-idp/oauth2/token"));
  }

  @Test
  void repeatingTheKeyDoesNotReturnTheSecretAgain() {
    createCard("Entrada de pedidos", "in-key-2").then().statusCode(201);

    createCard("Entrada de pedidos", "in-key-2").then().statusCode(201)
        .body("clientSecret", nullValue())
        .body("tokenUrl", nullValue());
  }

  @Test
  void aSignalRunIntegrationHasNoTarget() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-3")
        .body(Map.of("name", "Sinal de execução", "kind", "SIGNAL_RUN",
            "enabled", true))
        .post(INBOUND)
        .then().statusCode(201)
        .body("kind", is("SIGNAL_RUN"))
        .body("target", nullValue())
        .body("clientSecret", startsWith("secret-client-"));
  }

  @Test
  void aMessagePublicationIntegrationHasNoTarget() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-message")
        .body(Map.of("name", "Pedidos", "kind", "PUBLISH_MESSAGE",
            "enabled", true))
        .post(INBOUND)
        .then().statusCode(201)
        .body("kind", is("PUBLISH_MESSAGE"))
        .body("target", nullValue());
  }

  @Test
  void aCardIntegrationWithoutTargetIsRefusedWithFields() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-4")
        .body(Map.of("name", "Sem alvo", "kind", "CREATE_CARD",
            "enabled", true))
        .post(INBOUND)
        .then().statusCode(422)
        .body("error.code", is("inbound_integration_invalid"))
        .body("error.fields", not(empty()));
  }

  @Test
  void anUnknownKindIsAnInvalidEntry() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-5")
        .body(Map.of("name", "Tipo novo", "kind", "WEBHOOK", "enabled", true))
        .post(INBOUND)
        .then().statusCode(400);
  }

  @Test
  void listsTheIntegrationsWithoutSecret() {
    createCard("Entrada de pedidos", "in-key-6").then().statusCode(201);

    given().get(INBOUND).then().statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].name", is("Entrada de pedidos"))
        .body("items[0].clientSecret", nullValue())
        .body("items[0].tokenUrl", nullValue());
  }

  @Test
  void changesTheNameAndDisablesWithTheCurrentRevision() {
    String id = createdId("Entrada de pedidos", "in-key-7");

    change(id, "1", "in-key-8", "Entrada renomeada", false)
        .then().statusCode(200)
        .header("ETag", "\"2\"")
        .body("name", is("Entrada renomeada"))
        .body("enabled", is(false))
        .body("clientSecret", nullValue());
  }

  @Test
  void aChangeWithAnOldRevisionIsRefused() {
    String id = createdId("Entrada de pedidos", "in-key-9");
    change(id, "1", "in-key-10", "Primeira", true).then().statusCode(200);

    change(id, "1", "in-key-11", "Velha", true).then().statusCode(412);
  }

  @Test
  void aChangeWithoutIfMatchIsRequired() {
    String id = createdId("Entrada de pedidos", "in-key-12");

    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-13")
        .body(Map.of("name", "Sem revisão", "enabled", true))
        .patch(INBOUND + "/" + id)
        .then().statusCode(428);
  }

  @Test
  void revokingRemovesTheIntegrationFromTheList() {
    String id = createdId("Entrada de pedidos", "in-key-14");

    given().header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-15")
        .delete(INBOUND + "/" + id)
        .then().statusCode(204);

    given().get(INBOUND).then().statusCode(200).body("items", empty());
  }

  @Test
  void anotherWorkspaceDoesNotSeeTheIntegration() {
    String id = createdId("Entrada de pedidos", "in-key-16");

    given().contentType(ContentType.JSON)
        .header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-17")
        .body(Map.of("name", "Outro", "enabled", false))
        .patch("/v1/workspaces/w-2/inbound-integrations/" + id)
        .then().statusCode(404);
  }

  @Test
  void receptionsOfANewIntegrationAreAnEmptyLastPage() {
    String id = createdId("Entrada de pedidos", "in-key-18");

    given().get(INBOUND + "/" + id + "/receptions").then().statusCode(200)
        .body("items", empty())
        .body("nextCursor", nullValue());
  }

  @Test
  void anIdentityProviderOutageIsAnUnavailableReplyWithoutDetail() {
    inbound.identityDown(true);

    createCard("Entrada de pedidos", "in-key-19").then().statusCode(503)
        .body("error.code", is("identity_provider_unavailable"))
        .body("error.message", not(startsWith("cognito")))
        .body("error.message", not(startsWith("secret")));
  }

  @Test
  void aPersonWithoutManageWorkspaceCannotCreate() {
    grants.grant(EnumSet.noneOf(IntegrationPermission.class));

    createCard("Entrada de pedidos", "in-key-20").then().statusCode(403);
    given().get(INBOUND).then().statusCode(403);
  }

  @Test
  void anIntegrationWithoutEnabledStartsEnabled() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "in-key-22")
        .body(Map.of("name", "Sem ligado", "kind", "SIGNAL_RUN"))
        .post(INBOUND)
        .then().statusCode(201)
        .body("enabled", is(true));
  }

  @Test
  void aWorkspaceHoldsAtMostTwentyIntegrations() {
    for (int index = 1; index <= 20; index++) {
      createCard("Entrada " + index, "lim-" + index).then().statusCode(201);
    }

    createCard("Entrada 21", "lim-21").then().statusCode(422)
        .body("error.code", is("inbound_integration_limit_reached"));
  }

  @Test
  void aChangeCannotMoveTheKindOrTheTarget() {
    String id = createdId("Entrada de pedidos", "in-key-23");

    given().contentType(ContentType.JSON)
        .header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-24")
        .body(Map.of("name", "Entrada", "enabled", true, "kind", "SIGNAL_RUN",
            "target", Map.of("boardId", "outro", "columnId", "outra")))
        .patch(INBOUND + "/" + id)
        .then().statusCode(200)
        .body("kind", is("CREATE_CARD"))
        .body("target.boardId", is("quadro-1"))
        .body("target.columnId", is("coluna-1"));
  }

  @Test
  void aRevocationWhileTheIdentityProviderIsDownIsUnavailableAndRepeatable() {
    String id = createdId("Entrada de pedidos", "in-key-25");
    inbound.identityDown(true);

    given().header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-26")
        .delete(INBOUND + "/" + id)
        .then().statusCode(503)
        .body("error.code", is("identity_provider_unavailable"));

    inbound.identityDown(false);
    given().header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-26")
        .delete(INBOUND + "/" + id)
        .then().statusCode(204);
  }

  @Test
  void receptionsArePagedFromTheNewestWithACursor() {
    String id = createdId("Entrada de pedidos", "in-key-27");
    WorkspaceId workspace = new WorkspaceId("w-1");
    IntegrationId integration = new IntegrationId(id);
    inbound.save(workspace, integration, new InboundReception(
        Instant.parse("2026-12-18T10:00:01Z"), "sender-1",
        InboundReception.Outcome.ACCEPTED, null));
    inbound.save(workspace, integration, new InboundReception(
        Instant.parse("2026-12-18T10:00:02Z"), "sender-2",
        InboundReception.Outcome.ACCEPTED, null));
    inbound.save(workspace, integration, new InboundReception(
        Instant.parse("2026-12-18T10:00:03Z"), "sender-3",
        InboundReception.Outcome.ACCEPTED, null, InboundKind.CREATE_CARD,
        "Novo contato"));

    given().get(INBOUND + "/" + id + "/receptions?limit=2").then()
        .statusCode(200)
        .body("items", hasSize(2))
        .body("items[0].senderKey", is("sender-3"))
        .body("items[1].senderKey", is("sender-2"))
        .body("items[0].outcome", is("ACCEPTED"))
        .body("items[0].kind", is("CREATE_CARD"))
        .body("items[0].summary", is("Novo contato"))
        .body("items[1].kind", nullValue())
        .body("items[1].summary", nullValue())
        .body("items[1].reason", nullValue())
        .body("nextCursor", is("2"));

    given().get(INBOUND + "/" + id + "/receptions?limit=2&cursor=2").then()
        .statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].senderKey", is("sender-1"))
        .body("items[0].kind", nullValue())
        .body("items[0].summary", nullValue())
        .body("nextCursor", nullValue());
  }

  private Response createCard(String name, String key) {
    return given().contentType(ContentType.JSON)
        .header("Idempotency-Key", key)
        .body(Map.of("name", name, "kind", "CREATE_CARD",
            "target", Map.of("boardId", "quadro-1", "columnId", "coluna-1"),
            "enabled", true))
        .post(INBOUND);
  }

  private String createdId(String name, String key) {
    return createCard(name, key).then().statusCode(201).extract().path("id");
  }

  private Response change(String id, String revision, String key, String name,
      boolean enabled) {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"")
        .header("Idempotency-Key", key)
        .body(Map.of("name", name, "enabled", enabled))
        .patch(INBOUND + "/" + id);
  }

  private static void assertRefusalObserved(CapturedLog log,
      MeasureLines measures) {
    assertTrue(log.messages().contains("Write refused: workspace deleted"
        + " effect=inbound_integration workspaceId=w-1"));
    assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
  }

  @Test
  void refusesToCreateAnIntegrationOfADeletedWorkspace() {
    inbound.deleteWorkspace(new WorkspaceId("w-1"));

    try (CapturedLog log = CapturedLog.of(RefusedWrites.class);
        MeasureLines measures = MeasureLines.capture()) {
      createCard("Entrada de pedidos", "in-key-d1").then().statusCode(403)
          .body("error.code", is("forbidden"))
          .body("clientSecret", nullValue());

      assertRefusalObserved(log, measures);
    }
    given().get(INBOUND).then().body("items", empty());
  }

  @Test
  void refusesToChangeAnIntegrationOfADeletedWorkspace() {
    String id = createdId("Entrada de pedidos", "in-key-d2");
    inbound.deleteWorkspace(new WorkspaceId("w-1"));

    try (CapturedLog log = CapturedLog.of(RefusedWrites.class);
        MeasureLines measures = MeasureLines.capture()) {
      change(id, "1", "in-key-d3", "Outro", true).then().statusCode(403)
          .body("error.code", is("forbidden"));

      assertRefusalObserved(log, measures);
    }
    given().get(INBOUND).then()
        .body("items[0].name", is("Entrada de pedidos"));
  }
}
