package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.CapturedLog;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.Scenario;
import dev.processplatform.integration.core.domain.model.WebhookId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

@QuarkusTest
@TestSecurity(user = "p-1")
@OidcSecurity(claims = {
    @Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "client_id", value = "client-test"),
    @Claim(key = "token_use", value = "access")})
class WebhooksResourceTest extends ResourceTestBase {

  @Test
  void listsTheSubscriptionsOfTheWorkspaceWithoutSecret() {
    createdId("Financeiro");

    given().get(WEBHOOKS).then().statusCode(200)
        .body("items", hasSize(1))
        .body("items[0].name", is("Financeiro"))
        .body("items[0].secret", nullValue());
  }

  @Test
  void createReturnsTheSecretOnceWithLocationAndEtag() {
    create("Financeiro", "key-1").then().statusCode(201)
        .header("Location", startsWith(WEBHOOKS))
        .header("ETag", "\"1\"")
        .body("secret", startsWith("whsec_"))
        .body("removalPending", is(false));
  }

  @Test
  void replayWithTheSameKeyReturnsTheSubscriptionWithoutSecret() {
    create("Financeiro", "key-1").then().statusCode(201);

    create("Financeiro", "key-1").then().statusCode(201)
        .body("secret", nullValue())
        .body("name", is("Financeiro"));
    given().get(WEBHOOKS).then().body("items", hasSize(1));
  }

  @Test
  void reusedKeyWithAnotherBodyIsRefused() {
    create("Financeiro", "key-1").then().statusCode(201);

    create("Outro", "key-1").then().statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void missingIdempotencyKeyIsRefused() {
    given().contentType(ContentType.JSON)
        .body(body("Financeiro", HTTPS_URL))
        .post(WEBHOOKS).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void invalidDestinationIsRefusedWithTheField() {
    create("Financeiro", "key-1").then().statusCode(201);
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "key-2")
        .body(body("Financeiro", "http://hooks.example.com/in"))
        .post(WEBHOOKS).then().statusCode(422)
        .body("error.code", is("invalid_destination"))
        .body("error.fields[0].name", is("url"));
  }

  @Test
  void invalidNameIsRefusedAsWebhookInvalid() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "key-1")
        .body(body(" ", HTTPS_URL))
        .post(WEBHOOKS).then().statusCode(422)
        .body("error.code", is("webhook_invalid"));
  }

  @Test
  void missingRequiredFieldIsRefusedAsInvalidInput() {
    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "key-1")
        .body(Map.of("url", HTTPS_URL, "events", EVENTS))
        .post(WEBHOOKS).then().statusCode(400);
  }

  @Test
  void reachingTheLimitIsRefused() {
    store.fake().limitTo(1);
    createdId("Primeira");

    create("Segunda", "key-2").then().statusCode(422)
        .body("error.code", is("webhook_limit_reached"));
  }

  @Test
  void changeReplacesTheDefinitionAndBumpsTheEtag() {
    String id = createdId("Financeiro");

    change(id, "1", "key-2", "Novo").then().statusCode(200)
        .header("ETag", "\"2\"")
        .body("name", is("Novo"))
        .body("secret", nullValue());
  }

  @Test
  void changeWithoutIfMatchIsRequiredAs428() {
    String id = createdId("Financeiro");

    given().contentType(ContentType.JSON)
        .header("Idempotency-Key", "key-2")
        .body(body("Novo", HTTPS_URL))
        .patch(WEBHOOKS + "/" + id).then().statusCode(428)
        .body("error.code", is("precondition_required"));
  }

  @Test
  void changeWithAStaleRevisionIsRefusedAs412() {
    String id = createdId("Financeiro");

    change(id, "9", "key-2", "Novo").then().statusCode(412)
        .body("error.code", is("precondition_failed"));
  }

  @Test
  void changeOfAnUnknownSubscriptionIsNotFound() {
    change("sub-x", "1", "key-2", "Novo").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void changeOfASubscriptionBeingRemovedIsRefusedAs409() {
    store.fake().seed(Scenario.subscription(new WebhookId("sub-9"), 1)
        .markedForRemoval());

    change("sub-9", "1", "key-2", "Novo").then().statusCode(409)
        .body("error.code", is("webhook_removal_pending"));
  }

  @Test
  void removeDeletesTheSubscriptionAndReturns204() {
    String id = createdId("Financeiro");

    remove(id, "1", "key-2").then().statusCode(204);

    given().get(WEBHOOKS).then().body("items", empty());
  }

  @Test
  void removeWithoutIfMatchIsRequiredAs428() {
    String id = createdId("Financeiro");

    given().header("Idempotency-Key", "key-2").delete(WEBHOOKS + "/" + id)
        .then().statusCode(428);
  }

  @Test
  void removeWithAStaleRevisionIsRefusedAs412() {
    String id = createdId("Financeiro");

    remove(id, "9", "key-2").then().statusCode(412);
  }

  @Test
  void removeOfAnUnknownSubscriptionIsNotFound() {
    remove("sub-x", "1", "key-2").then().statusCode(404);
  }

  @Test
  void failedSecretRemovalKeepsTheSubscriptionMarkedAndIsNotSilent() {
    String id = createdId("Financeiro");
    store.fake().failSecretRemove();

    remove(id, "1", "key-2").then().statusCode(500);

    given().get(WEBHOOKS).then().body("items[0].removalPending", is(true));
    store.fake().stopFailing();
    remove(id, "1", "key-3").then().statusCode(204);
    given().get(WEBHOOKS).then().body("items", empty());
  }

  @Test
  void subscriptionsOfAnotherWorkspaceAreNotListed() {
    createdId("Financeiro");

    given().get("/v1/workspaces/w-2/webhooks").then().statusCode(200)
        .body("items", empty());
  }

  @Test
  void anotherWorkspaceCannotChangeTheSubscription() {
    String id = createdId("Financeiro");

    given().contentType(ContentType.JSON)
        .header("If-Match", "\"1\"")
        .header("Idempotency-Key", "key-3")
        .body(body("Novo", HTTPS_URL))
        .patch("/v1/workspaces/w-2/webhooks/" + id).then().statusCode(404);
    given().get(WEBHOOKS).then().body("items[0].name", is("Financeiro"));
  }

  private static void assertRefusalObserved(CapturedLog log,
      MeasureLines measures) {
    assertTrue(log.messages().contains(
        "Write refused: workspace deleted effect=webhook workspaceId=w-1"));
    assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
  }

  @Test
  void refusesToCreateAWebhookOfADeletedWorkspace() {
    store.fake().refuseWritesWhen(new WorkspaceId("w-1")::equals);

    try (CapturedLog log = CapturedLog.of(RefusedWrites.class);
        MeasureLines measures = MeasureLines.capture()) {
      create("Financeiro", "key-d1").then().statusCode(403)
          .body("error.code", is("forbidden"))
          .body("error.fields", nullValue());

      assertRefusalObserved(log, measures);
    }
    given().get(WEBHOOKS).then().body("items", hasSize(0));
  }

  @Test
  void refusesToChangeAWebhookOfADeletedWorkspace() {
    String id = createdId("Financeiro");
    store.fake().refuseWritesWhen(new WorkspaceId("w-1")::equals);

    try (CapturedLog log = CapturedLog.of(RefusedWrites.class);
        MeasureLines measures = MeasureLines.capture()) {
      change(id, "1", "key-d2", "Outro").then().statusCode(403)
          .body("error.code", is("forbidden"));

      assertRefusalObserved(log, measures);
    }
    given().get(WEBHOOKS).then().body("items[0].name", is("Financeiro"));
  }
}
