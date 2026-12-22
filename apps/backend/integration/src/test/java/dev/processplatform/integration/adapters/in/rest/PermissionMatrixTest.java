package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

import java.time.Instant;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.Response;

/**
 * Cada rota de administração recusa a pessoa sem {@code workspace:manage} com
 * 403, antes de qualquer outra checagem (ADR 0033). Com a permissão, as seis
 * rotas respondem; e a escrita negada não grava nada.
 */
@QuarkusTest
@TestSecurity(user = "p-1")
@OidcSecurity(claims = {
    @Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class PermissionMatrixTest extends ResourceTestBase {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final Instant AT = Instant.parse("2026-12-16T12:00:00Z");

  @Test
  void everyAdministrationRouteRefusesAPersonWithoutManageWorkspace() {
    store.fake().seed(Scenario.subscription(WEBHOOK, 1));
    grants.grant(EnumSet.noneOf(IntegrationPermission.class));

    deny(given().get(WEBHOOKS));
    deny(create("Financeiro", "key-1"));
    deny(change("sub-1", "1", "key-2", "Novo"));
    deny(remove("sub-1", "1", "key-3"));
    deny(given().get(WEBHOOKS + "/sub-1/deliveries"));
    deny(given().header("Idempotency-Key", "key-4")
        .post(WEBHOOKS + "/sub-1/deliveries/1-x/redeliveries"));
  }

  @Test
  void aDeniedWriteChangesNothing() {
    store.fake().seed(Scenario.subscription(WEBHOOK, 1));
    String nameBefore = listedName();
    grants.grant(EnumSet.noneOf(IntegrationPermission.class));

    deny(create("Financeiro", "key-1"));
    deny(change("sub-1", "1", "key-2", "Novo"));
    deny(remove("sub-1", "1", "key-3"));

    grants.grant(EnumSet.allOf(IntegrationPermission.class));
    given().get(WEBHOOKS).then().statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].id", is("sub-1"))
        .body("items[0].name", is(nameBefore));
  }

  @Test
  void everyAdministrationRouteAnswersAPersonWithManageWorkspace() {
    store.fake().seed(Scenario.subscription(WEBHOOK, 1));
    store.fake().seed(delivered(1));

    given().get(WEBHOOKS).then().statusCode(200);
    create("Financeiro", "key-1").then().statusCode(201);
    change("sub-1", "1", "key-2", "Novo").then().statusCode(200);
    given().get(WEBHOOKS + "/sub-1/deliveries").then().statusCode(200);
    given().header("Idempotency-Key", "key-4")
        .post(WEBHOOKS + "/sub-1/deliveries/" + deliveryId(1)
            + "/redeliveries")
        .then().statusCode(202);
    remove("sub-1", "2", "key-3").then().statusCode(204);
  }

  @Test
  void everyInboundIntegrationRouteRefusesAPersonWithoutManageWorkspace() {
    grants.grant(EnumSet.noneOf(IntegrationPermission.class));
    String inbound = WS + "/inbound-integrations";
    deny(given().get(inbound));
    deny(given().contentType(io.restassured.http.ContentType.JSON)
        .header("Idempotency-Key", "in-key-1")
        .body(java.util.Map.of("name", "Entrada", "kind", "SIGNAL_RUN",
            "enabled", true))
        .post(inbound));
    deny(given().contentType(io.restassured.http.ContentType.JSON)
        .header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-2")
        .body(java.util.Map.of("name", "Entrada", "enabled", false))
        .patch(inbound + "/int-1"));
    deny(given().header("If-Match", "\"1\"")
        .header("Idempotency-Key", "in-key-3")
        .delete(inbound + "/int-1"));
    deny(given().get(inbound + "/int-1/receptions"));
  }

  private String listedName() {
    return given().get(WEBHOOKS).then().statusCode(200).extract()
        .path("items[0].name");
  }

  private WebhookDelivery delivered(int index) {
    WebhookDelivery pending = WebhookDelivery.pending(
        new DeliveryId(deliveryId(index)), Scenario.WORKSPACE, WEBHOOK,
        "evt-" + index, WebhookEvent.CARD_CREATED, AT, "{}", AT);
    return new WebhookDelivery(pending.id(), Scenario.WORKSPACE, WEBHOOK,
        pending.eventId(), WebhookEvent.CARD_CREATED, AT, "{}",
        DeliveryState.DELIVERED, 1, 200, "ok", "v1,abc", null, AT);
  }

  private static String deliveryId(int index) {
    return String.format("%013d-%04d", AT.toEpochMilli(), index);
  }

  private static void deny(Response response) {
    response.then().statusCode(403).body("error.code", is("forbidden"));
  }
}
