package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;

import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

/**
 * O que os testes das rotas dividem: as portas em memória e as permissões da
 * pessoa, esvaziadas e concedidas a cada teste.
 */
abstract class ResourceTestBase {

  static final String WS = "/v1/workspaces/w-1";
  static final String WEBHOOKS = WS + "/webhooks";
  static final String HTTPS_URL = "https://hooks.example.com/in";
  static final List<String> EVENTS = List.of("card.created.v1");

  @Inject
  InMemoryWebhookStore store;

  @Inject
  InMemoryGrants grants;

  @BeforeEach
  void startEmpty() {
    store.clear();
    grants.grant(EnumSet.allOf(IntegrationPermission.class));
  }

  static Map<String, Object> body(String name, String url) {
    return Map.of("name", name, "url", url, "events", EVENTS, "enabled",
        true);
  }

  Response create(String name, String key) {
    return given().contentType(ContentType.JSON)
        .header("Idempotency-Key", key)
        .body(body(name, HTTPS_URL))
        .post(WEBHOOKS);
  }

  String createdId(String name) {
    return create(name, "create-" + name).then().statusCode(201).extract()
        .path("id");
  }

  Response change(String id, String revision, String key, String name) {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"")
        .header("Idempotency-Key", key)
        .body(body(name, HTTPS_URL))
        .patch(WEBHOOKS + "/" + id);
  }

  Response remove(String id, String revision, String key) {
    return given().header("If-Match", "\"" + revision + "\"")
        .header("Idempotency-Key", key)
        .delete(WEBHOOKS + "/" + id);
  }
}
