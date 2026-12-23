package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSettings;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.RecipientDomains;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ConnectionsResourceTest extends ResourceTestBase {

  static final String CONNECTIONS = WS + "/connections";
  static final String TOKEN = "Bearer s3cr3t-valor";
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final String API = "https://api.example.com";

  @BeforeEach
  void manageTheWorkspace() {
    List<String> managing = new ArrayList<>(ALL);
    managing.add("workspace:manage");
    grant(managing);
  }

  static Map<String, Object> http(String name) {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("type", "http");
    body.put("destination", API);
    return body;
  }

  static Map<String, Object> authenticated(String name) {
    Map<String, Object> body = http(name);
    body.put("capacity", 3);
    body.put("idempotencyHeader", "Idempotency-Key");
    body.put("authHeader", "Authorization");
    body.put("secret", TOKEN);
    return body;
  }

  static Response post(Map<String, Object> body) {
    return given().contentType(ContentType.JSON).body(body).post(CONNECTIONS);
  }

  static Response patch(String id, Map<String, Object> body) {
    return patch(id, revisionOf(id), body);
  }

  static Response patch(String id, long revision, Map<String, Object> body) {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"").body(body)
        .patch(CONNECTIONS + "/" + id);
  }

  static Response delete(String id) {
    return given().header("If-Match", "\"" + revisionOf(id) + "\"")
        .delete(CONNECTIONS + "/" + id);
  }

  /** A revisão corrente, lida do ETag, como o painel faz antes de mudar. */
  static long revisionOf(String id) {
    String etag = given().get(CONNECTIONS + "/" + id).then().statusCode(200)
        .extract().header("ETag");
    return Long.parseLong(etag.replace("\"", ""));
  }

  static String createdId(Map<String, Object> body) {
    return post(body).then().statusCode(201).extract().path("connectionId");
  }

  @Test
  void createsAConnectionKeepingTheSecretOnlyInTheVault() {
    Response created = post(authenticated("Pedidos"));

    created.then().statusCode(201).header("ETag", equalTo("\"1\""))
        .header("Location", endsWith("/v1/workspaces/w-1/connections/"
            + created.path("connectionId")))
        .body("workspaceId", equalTo("w-1"))
        .body("name", equalTo("Pedidos")).body("type", equalTo("http"))
        .body("destination", equalTo(API)).body("capacity", equalTo(3))
        .body("idempotencyHeader", equalTo("Idempotency-Key"))
        .body("authHeader", equalTo("Authorization"))
        .body("secretConfigured", equalTo(true))
        .body("revision", equalTo(1)).body("secret", nullValue());
    assertEquals(Optional.of(TOKEN), secrets.valueOf(WORKSPACE,
        new ConnectionId(created.path("connectionId"))));
  }

  @Test
  void createsAConnectionWithTheDefaultCapacity() {
    post(http("Pedidos")).then().statusCode(201)
        .body("capacity", equalTo(5)).body("secretConfigured", equalTo(false))
        .body("idempotencyHeader", nullValue());
  }

  @Test
  void listsShowsAndChangesTheConnections() {
    String orders = createdId(http("Pedidos"));
    createdId(http("Clientes"));

    given().get(CONNECTIONS).then().statusCode(200).body("items", hasSize(2))
        .body("items.name", equalTo(List.of("Clientes", "Pedidos")));
    given().get(CONNECTIONS + "/" + orders).then().statusCode(200)
        .header("ETag", equalTo("\"1\"")).body("name", equalTo("Pedidos"));
    patch(orders, 1, Map.of("name", "Pedidos novos", "capacity", 9)).then()
        .statusCode(200).header("ETag", equalTo("\"2\""))
        .body("name", equalTo("Pedidos novos"))
        .body("capacity", equalTo(9)).body("destination", equalTo(API))
        .body("revision", equalTo(2));
  }

  @Test
  void removesTheSecretWithAnEmptyText() {
    String id = createdId(authenticated("Pedidos"));

    patch(id, Map.of("authHeader", "", "secret", "")).then().statusCode(200)
        .body("secretConfigured", equalTo(false))
        .body("authHeader", nullValue());
    assertEquals(0, secrets.size());
  }

  @Test
  void clearsAHeaderWithAnExplicitNullAndKeepsTheAbsentOnes() {
    String id = createdId(authenticated("Pedidos"));
    Map<String, Object> body = new HashMap<>();
    body.put("idempotencyHeader", null);

    patch(id, body).then().statusCode(200)
        .body("idempotencyHeader", nullValue())
        .body("authHeader", equalTo("Authorization"))
        .body("secretConfigured", equalTo(true));
  }

  @Test
  void requiresTheIfMatchToChangeOrRemove() {
    String id = createdId(http("Pedidos"));

    given().contentType(ContentType.JSON).body(Map.of("name", "X"))
        .patch(CONNECTIONS + "/" + id).then().statusCode(428)
        .body("error.code", equalTo("precondition_required"));
    given().delete(CONNECTIONS + "/" + id).then().statusCode(428);
    given().header("If-Match", "\"abc\"").delete(CONNECTIONS + "/" + id)
        .then().statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAChangeOrRemovalOverAnOldRevision() {
    String id = createdId(http("Pedidos"));
    patch(id, 1, Map.of("name", "Pedidos novos")).then().statusCode(200);

    patch(id, 1, Map.of("name", "Outro")).then().statusCode(412)
        .body("error.code", equalTo("precondition_failed"));
    given().header("If-Match", "\"1\"").delete(CONNECTIONS + "/" + id)
        .then().statusCode(412);
  }

  @Test
  void removesTheConnectionAndItsSecret() {
    String id = createdId(authenticated("Pedidos"));

    delete(id).then().statusCode(204);

    given().get(CONNECTIONS + "/" + id).then().statusCode(404)
        .body("error.code", equalTo("connection_not_found"));
    assertEquals(0, secrets.size());
  }

  @Test
  void refusesRemovingAConnectionThatAPublishedVersionUses() {
    String id = createdId(http("Pedidos"));
    connections.markUsed(WORKSPACE, Set.of(new ConnectionId(id)));

    delete(id).then().statusCode(409)
        .body("error.code", equalTo("connection_in_use"));
  }

  @Test
  void refusesATakenNameAnInvalidDestinationAndInvalidFields() {
    createdId(http("Pedidos"));
    Map<String, Object> local = http("Local");
    local.put("destination", "ftp://example.com");
    Map<String, Object> empty = http("Vazia");
    empty.put("capacity", 0);

    post(http(" pedidos")).then().statusCode(409)
        .body("error.code", equalTo("connection_name_taken"));
    post(local).then().statusCode(422)
        .body("error.code", equalTo("invalid_destination"));
    post(empty).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesChangingTheTypeOfAConnection() {
    String id = createdId(http("Pedidos"));

    patch(id, Map.of("type", "email")).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void answersNotFoundForAMissingConnection() {
    patch("c-missing", 1, Map.of("name", "X")).then().statusCode(404)
        .body("error.code", equalTo("connection_not_found"));
    given().header("If-Match", "\"1\"").delete(CONNECTIONS + "/c-missing")
        .then().statusCode(404);
  }

  @Test
  void letsWhoDrawsProcessesReadButNotChangeTheConnections() {
    String id = createdId(http("Pedidos"));
    grant(ALL);

    given().get(CONNECTIONS).then().statusCode(200).body("items", hasSize(1));
    given().get(CONNECTIONS + "/" + id).then().statusCode(200);
    post(http("Outra")).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    patch(id, 1, Map.of("name", "X")).then().statusCode(403);
    given().header("If-Match", "\"1\"").delete(CONNECTIONS + "/" + id)
        .then().statusCode(403);
  }

  @Test
  void refusesTheConnectionsToWhoNeitherReadsProcessesNorManages() {
    String id = createdId(http("Pedidos"));
    grant(List.of("processes:create"));

    given().get(CONNECTIONS).then().statusCode(403);
    given().get(CONNECTIONS + "/" + id).then().statusCode(403);
  }

  @Test
  @TestSecurity(user = "worker-client")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "worker-test"),
      @Claim(key = "scope",
          value = "process-platform-services/processes.read")})
  void letsTheActivityWorkerReadTheConnectionOfACheck() {
    String id = "c-worker";
    connections.add(Connection.create(new ConnectionId(id), WORKSPACE,
        new ConnectionSettings("Cadastro", ConnectionType.HTTP, API, 5, null,
            null, 120, RecipientDomains.none()),
        false, Instant.parse("2026-12-23T10:00:00Z"))).await().indefinitely();

    given().get(CONNECTIONS + "/" + id).then().statusCode(200)
        .body("destination", equalTo(API));
    given().header("If-Match", "\"1\"").delete(CONNECTIONS + "/" + id)
        .then().statusCode(403);
  }

  @Test
  @TestSecurity(user = "run-client")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "machine-test"),
      @Claim(key = "scope",
          value = "process-platform-services/processes.read")})
  void letsTheMachineClientReadOnlyAConnection() {
    String id = "c-machine";
    connections.add(Connection.create(new ConnectionId(id), WORKSPACE,
        new ConnectionSettings("Pedidos", ConnectionType.HTTP, API, 5, null,
            null, 120, RecipientDomains.none()),
        false, Instant.parse("2026-12-13T10:00:00Z"))).await().indefinitely();

    given().get(CONNECTIONS + "/" + id).then().statusCode(200)
        .body("destination", equalTo(API))
        .body("ratePerMinute", equalTo(120))
        .body("allowedRecipientDomains", hasSize(0))
        .body("secretConfigured", equalTo(false));
    given().get(CONNECTIONS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    post(http("Outra")).then().statusCode(403);
    given().header("If-Match", "\"1\"").delete(CONNECTIONS + "/" + id)
        .then().statusCode(403);
    verify(access, never()).me(anyString());
  }

  @Test
  void neverPrintsTheSecretOfARequest() {
    CreateConnectionRequest create = new CreateConnectionRequest("Pedidos",
        "http", API, 5, null, "Authorization", null, null, TOKEN);
    ChangeConnectionRequest change = new ChangeConnectionRequest();
    change.setSecret(TOKEN);

    assertTrue(create.toString().contains("[redacted]"));
    assertFalse(create.toString().contains(TOKEN));
    assertFalse(change.toString().contains(TOKEN));
  }

  static Map<String, Object> email(String name) {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("type", "email");
    body.put("destination", "atendimento@example.com");
    return body;
  }

  @Test
  void createsWithTheDefaultRateLimitAndNoRecipientRestriction() {
    post(http("Pedidos")).then().statusCode(201)
        .body("ratePerMinute", equalTo(60))
        .body("allowedRecipientDomains", hasSize(0));
  }

  @Test
  void keepsTheRateLimitAndTheRecipientDomainsOfAnEmailConnection() {
    Map<String, Object> body = email("Avisos");
    body.put("ratePerMinute", 30);
    body.put("allowedRecipientDomains",
        List.of("Example.com", "parceiro.com.br"));

    String id = createdId(body);

    given().get(CONNECTIONS + "/" + id).then().statusCode(200)
        .body("destination", equalTo("atendimento@example.com"))
        .body("ratePerMinute", equalTo(30))
        .body("allowedRecipientDomains",
            equalTo(List.of("example.com", "parceiro.com.br")));
  }

  @Test
  void changesTheRateLimitAndClearsTheDomainsWithAnExplicitNull() {
    Map<String, Object> body = email("Avisos");
    body.put("allowedRecipientDomains", List.of("example.com"));
    String id = createdId(body);

    patch(id, Map.of("ratePerMinute", 600)).then().statusCode(200)
        .body("ratePerMinute", equalTo(600))
        .body("allowedRecipientDomains", equalTo(List.of("example.com")));
    Map<String, Object> cleared = new HashMap<>();
    cleared.put("allowedRecipientDomains", null);
    patch(id, cleared).then().statusCode(200)
        .body("allowedRecipientDomains", hasSize(0));
  }

  @Test
  void refusesARateLimitOrRecipientDomainsOutOfTheRules() {
    Map<String, Object> fast = http("Rápida");
    fast.put("ratePerMinute", 601);
    Map<String, Object> httpWithDomains = http("Com domínios");
    httpWithDomains.put("allowedRecipientDomains", List.of("example.com"));
    Map<String, Object> badDomain = email("Domínio ruim");
    badDomain.put("allowedRecipientDomains", List.of("*.example.com"));

    post(fast).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    post(httpWithDomains).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    post(badDomain).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesASecretWithALineBreakPointingTheSecretField() {
    Map<String, Object> body = authenticated("Pedidos");
    body.put("secret", "Bearer abc\r\nX-Admin: 1");

    post(body).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.fields[0].name", equalTo("secret"));
  }

  @Test
  void requiresTheSecretAgainToMoveItToAnotherServer() {
    String id = createdId(authenticated("Pedidos"));

    patch(id, Map.of("destination", "https://coletor.example.net")).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"))
        .body("error.fields[0].name", equalTo("secret"));
    patch(id, Map.of("destination", "https://coletor.example.net", "secret",
        "Bearer novo")).then().statusCode(200)
        .body("destination", equalTo("https://coletor.example.net"))
        .body("secretConfigured", equalTo(true));
  }

  @Test
  void acceptsTheLocalDestinationsInTheTestEnvironment() {
    Map<String, Object> body = authenticated("Simulado");
    body.put("destination", "http://mock-api:8080/hooks");

    post(body).then().statusCode(201).body("secretConfigured", equalTo(true));
  }
}
