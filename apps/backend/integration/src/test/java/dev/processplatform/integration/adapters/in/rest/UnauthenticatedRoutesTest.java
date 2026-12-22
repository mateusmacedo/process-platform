package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

/**
 * Sem token, cada rota de administração e de entregas responde 401 antes de
 * qualquer checagem de permissão ou efeito. Esta classe não tem identidade de
 * teste, de propósito.
 */
@QuarkusTest
class UnauthenticatedRoutesTest extends ResourceTestBase {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");

  @Test
  void everyAdministrationRouteRefusesARequestWithoutAToken() {
    store.fake().seed(Scenario.subscription(WEBHOOK, 1));

    unauthorized(given().get(WEBHOOKS));
    unauthorized(create("Financeiro", "key-1"));
    unauthorized(change("sub-1", "1", "key-2", "Novo"));
    unauthorized(remove("sub-1", "1", "key-3"));
    unauthorized(given().get(WEBHOOKS + "/sub-1/deliveries"));
    unauthorized(given().header("Idempotency-Key", "key-4")
        .post(WEBHOOKS + "/sub-1/deliveries/1-x/redeliveries"));
  }

  @Test
  void everyInboundIntegrationRouteRefusesARequestWithoutAToken() {
    String inbound = WS + "/inbound-integrations";
    unauthorized(given().get(inbound));
    unauthorized(given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "key-5")
        .body(java.util.Map.of("name", "Entrada", "kind", "SIGNAL_RUN",
            "enabled", true))
        .post(inbound));
    unauthorized(given().contentType(ContentType.JSON)
        .header("If-Match", "\"1\"")
        .header("Idempotency-Key", "key-6")
        .body(java.util.Map.of("name", "Entrada", "enabled", true))
        .patch(inbound + "/int-1"));
    unauthorized(given().header("If-Match", "\"1\"")
        .header("Idempotency-Key", "key-7")
        .delete(inbound + "/int-1"));
    unauthorized(given().get(inbound + "/int-1/receptions"));
  }

  private static void unauthorized(Response response) {
    response.then().statusCode(401);
  }
}
