package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookEvent;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;

@QuarkusTest
@TestSecurity(user = "p-1")
@OidcSecurity(claims = {
    @Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class WebhookDeliveriesResourceTest extends ResourceTestBase {

  private static final WebhookId WEBHOOK = new WebhookId("sub-1");
  private static final Instant AT = Instant.parse("2026-12-16T12:00:00Z");

  private void seedSubscription() {
    store.fake().seed(Scenario.subscription(WEBHOOK, 1));
  }

  private void seedDelivery(int index, DeliveryState state) {
    WebhookDelivery pending = WebhookDelivery.pending(
        new DeliveryId(String.format("%013d-%04d", AT.toEpochMilli(), index)),
        Scenario.WORKSPACE, WEBHOOK, "evt-" + index,
        WebhookEvent.CARD_CREATED, AT, "{}", AT);
    store.fake().seed(new WebhookDelivery(pending.id(), Scenario.WORKSPACE,
        WEBHOOK, pending.eventId(), WebhookEvent.CARD_CREATED, AT, "{}", state,
        1, 503, "indisponível", "v1,abc", null, AT));
  }

  private String deliveries() {
    return WEBHOOKS + "/sub-1/deliveries";
  }

  @Test
  void listsTheNewestDeliveryFirstWithoutNextCursor() {
    seedSubscription();
    seedDelivery(1, DeliveryState.DELIVERED);
    seedDelivery(2, DeliveryState.FAILED);

    given().get(deliveries()).then().statusCode(200)
        .body("items", hasSize(2))
        .body("items[0].eventId", is("evt-2"))
        .body("items[0].state", is("failed"))
        .body("items[0].lastStatusCode", is(503))
        .body("items[0].signature", is("v1,abc"))
        .body("nextCursor", nullValue());
  }

  @Test
  void pagesWithTheCursorWhenThereAreMoreDeliveries() {
    seedSubscription();
    for (int index = 1; index <= 21; index++) {
      seedDelivery(index, DeliveryState.DELIVERED);
    }

    String cursor = given().get(deliveries()).then().statusCode(200)
        .body("items", hasSize(20)).extract().path("nextCursor");
    given().get(deliveries() + "?cursor=" + cursor).then().statusCode(200)
        .body("items", hasSize(1))
        .body("nextCursor", nullValue());
  }

  @Test
  void deliveriesOfAnUnknownSubscriptionAreNotFound() {
    given().get(deliveries()).then().statusCode(404);
  }

  @Test
  void redeliverySchedulesTheDeliveryAndAnswers202() {
    seedSubscription();
    seedDelivery(1, DeliveryState.DELIVERED);

    given().header("Idempotency-Key", "redeliver-1")
        .post(deliveries() + "/" + deliveryId(1) + "/redeliveries").then()
        .statusCode(202)
        .body("id", is(deliveryId(1)))
        .body("state", is("pending"));
  }

  @Test
  void redeliveryWithAnOpenAttemptIsRefusedAs409() {
    seedSubscription();
    seedDelivery(1, DeliveryState.PENDING);

    given().header("Idempotency-Key", "redeliver-1")
        .post(deliveries() + "/" + deliveryId(1) + "/redeliveries").then()
        .statusCode(409).body("error.code", is("delivery_in_progress"));
  }

  @Test
  void redeliveryOfAnUnknownDeliveryIsNotFound() {
    seedSubscription();

    given().header("Idempotency-Key", "redeliver-1")
        .post(deliveries() + "/1-missing/redeliveries").then()
        .statusCode(404);
  }

  @Test
  void redeliveryWithoutIdempotencyKeyIsRefused() {
    seedSubscription();
    seedDelivery(1, DeliveryState.DELIVERED);

    given().post(deliveries() + "/" + deliveryId(1) + "/redeliveries").then()
        .statusCode(400);
  }

  @Test
  void theListIsEmptyWhenTheSubscriptionHasNoDeliveries() {
    seedSubscription();

    given().get(deliveries()).then().body("items", empty());
  }

  private static String deliveryId(int index) {
    return String.format("%013d-%04d", AT.toEpochMilli(), index);
  }
}
