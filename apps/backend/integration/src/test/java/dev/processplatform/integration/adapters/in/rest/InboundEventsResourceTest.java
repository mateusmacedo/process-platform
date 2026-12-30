package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.integration.CapturedLog;
import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;

/**
 * A rota de eventos com o token de máquina da integração "client-a": a
 * aceitação, a repetição, as recusas de chave e de carga, e a conferência por
 * pedido com a integração ativa do cliente.
 */
@QuarkusTest
@TestSecurity(user = "integration-a",
    roles = "process-platform-services/integrations.ingest")
@OidcSecurity(claims = {
    @Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-a"),
    @Claim(key = "token_use", value = "access")})
class InboundEventsResourceTest {

  static final String EVENTS = "/v1/workspaces/w-1/inbound-integrations/int-1/events";
  static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
  static final String VALID_CARD = "{\"title\":\"Pedido 12\"}";

  @Inject
  InMemoryInboundStore store;

  @Inject
  InMemoryInboundAcceptanceStore acceptances;

  @Inject
  InMemoryWorkspaceClosureStore closures;

  @Inject
  StubbedWorkspaceStatus workspaceStatus;

  @AfterEach
  void leaveTheWorkspaceActive() {
    closures.clear();
    workspaceStatus.clear();
  }

  @BeforeEach
  void startWithAnActiveCardIntegration() {
    closures.clear();
    workspaceStatus.clear();
    store.clear();
    acceptances.clear();
    store.seed(InboundIntegration.create(new IntegrationId("int-1"),
        new WorkspaceId("w-1"),
        InboundDefinition.of("Cadastro", InboundKind.CREATE_CARD, "board-1",
            "col-1", true),
        "client-a", new PersonId("p-1"), NOW));
  }

  @Test
  void acceptsAnEventWithAReceiptAndRepeatsTheSameReceipt() {
    String messageId = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-1").body(VALID_CARD)
        .post(EVENTS).then().statusCode(202)
        .header("X-Request-Id", notNullValue())
        .body("messageId", notNullValue())
        .body("receivedAt", notNullValue())
        .extract().path("messageId");

    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-1").body(VALID_CARD)
        .post(EVENTS).then().statusCode(202)
        .body("messageId", equalTo(messageId));
  }

  @Test
  void refusesTheEventOfADeletedWorkspaceWithTheBodyOfAnyOtherForbidden() {
    String usual = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-d1").body(VALID_CARD)
        .post(EVENTS.replace("int-1", "int-404")).then().statusCode(403)
        .extract().path("error.message");
    workspaceStatus.deleted();

    try (CapturedLog log = CapturedLog.of(InboundEventsResource.class);
        MeasureLines measures = MeasureLines.capture()) {
      given().contentType(ContentType.JSON)
          .header("Idempotency-Key", "evt-d2").body(VALID_CARD)
          .post(EVENTS).then().statusCode(403)
          .body("error.code", equalTo("forbidden"))
          .body("error.message", equalTo(usual))
          .body("error.fields", nullValue());

      assertTrue(log.messages().contains(
          "Effect refused: workspace deleted effect=inbound workspaceId=w-1"));
      assertEquals(1,
          measures.of("DeletedWorkspaceRefusals").size());
    }
  }

  @Test
  void answersUnavailableWhenTheSituationOfTheWorkspaceIsUnknown() {
    workspaceStatus.unavailable();

    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-u1").body(VALID_CARD)
        .post(EVENTS).then().statusCode(503)
        .body("error.code", equalTo("workspace_status_unavailable"));
  }

  @Test
  void refusesTheSameKeyWithAnotherPayload() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-2").body(VALID_CARD)
        .post(EVENTS).then().statusCode(202);

    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-2")
        .body("{\"title\":\"Outro pedido\"}")
        .post(EVENTS).then().statusCode(409)
        .body("error.code", equalTo("idempotency_key_reused"));
  }

  @Test
  void refusesAPayloadWithAnUnknownFieldWithItsName() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-3")
        .body("{\"title\":\"Pedido 12\",\"owner\":\"x\"}")
        .post(EVENTS).then().statusCode(422)
        .body("error.code", equalTo("inbound_message_invalid"))
        .body("error.fields.name", hasItem("owner"));
  }

  @Test
  void refusesAMissingIdempotencyKey() {
    given().contentType(ContentType.JSON).body(VALID_CARD)
        .post(EVENTS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAJsonBodyThatIsNotAnObjectWithTheServiceEnvelope() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-array").body("[1,2]")
        .post(EVENTS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.requestId", notNullValue());
  }

  @Test
  void refusesAMalformedJsonBodyWithTheServiceEnvelope() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-malformed").body("{\"title\":")
        .post(EVENTS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAnEmptyBodyWithTheServiceEnvelope() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-empty")
        .post(EVENTS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesABlankIdempotencyKey() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "   ").body(VALID_CARD)
        .post(EVENTS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void echoesTheRequestIdTheCallerSent() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-4")
        .header("X-Request-Id", "req-caller-1").body(VALID_CARD)
        .post(EVENTS).then().statusCode(202)
        .header("X-Request-Id", equalTo("req-caller-1"));
  }
}
