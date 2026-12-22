package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

/**
 * A rota de eventos recusa o token que não traz o escopo de ingestão, e o
 * token de outro cliente, sem integração ativa, com o mesmo erro neutro.
 */
@QuarkusTest
class InboundEventsAccessTest {

  static final String EVENTS = "/v1/workspaces/w-1/inbound-integrations/int-1/events";

  @Test
  @TestSecurity(user = "person-1")
  @OidcSecurity(claims = {
      @Claim(key = "iss", value = "https://issuer.test/pool"),
      @Claim(key = "client_id", value = "client-a"),
      @Claim(key = "token_use", value = "access")})
  void refusesATokenWithoutTheIngestionScope() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-scope")
        .body("{\"title\":\"Pedido 12\"}")
        .post(EVENTS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  @TestSecurity(user = "integration-a",
      roles = "process-platform-services/integrations.ingest")
  @OidcSecurity(claims = {
      @Claim(key = "iss", value = "https://issuer.test/pool"),
      @Claim(key = "token_use", value = "access")})
  void refusesATokenWithoutAClientId() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-no-client")
        .body("{\"title\":\"Pedido 12\"}")
        .post(EVENTS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  @TestSecurity(user = "integration-a",
      roles = "process-platform-services/integrations.ingest")
  @OidcSecurity(claims = {
      @Claim(key = "iss", value = "https://issuer.test/pool"),
      @Claim(key = "client_id", value = " "),
      @Claim(key = "token_use", value = "access")})
  void refusesATokenWithABlankClientId() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-blank-client")
        .body("{\"title\":\"Pedido 12\"}")
        .post(EVENTS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  @TestSecurity(user = "integration-b",
      roles = "process-platform-services/integrations.ingest")
  @OidcSecurity(claims = {
      @Claim(key = "iss", value = "https://issuer.test/pool"),
      @Claim(key = "client_id", value = "client-b"),
      @Claim(key = "token_use", value = "access")})
  void refusesAnotherClientWithoutAnActiveIntegration() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "evt-other")
        .body("{\"title\":\"Pedido 12\"}")
        .post(EVENTS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }
}
