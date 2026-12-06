package dev.playground.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import dev.playground.board.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

/**
 * O histórico do cartão lido da tabela do Floci, na ordem da chave
 * ({@code ACTIVITY#<instante>#<eventId>}) de trás para frente, e os campos de
 * transição no teto, gravados no item do cartão e do quadro e mantidos pelas
 * outras gravações.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociActivityTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final List<String> PERMISSIONS = List.of("boards:read",
      "boards:create", "boards:update", "boards:delete");
  private static final int CHECKLIST_ITEMS = 20;

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  DynamoDbAsyncClient dynamo;

  private String workspace;

  @BeforeEach
  void useFreshWorkspace() {
    workspace = "w-floci-" + UUID.randomUUID();
    AccessClient.Me person = new AccessClient.Me("p-floci",
        List.of(new AccessClient.JoinedWorkspace(workspace, PERMISSIONS)));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(person));
  }

  @AfterEach
  void removeWhatTheTestWrote() {
    Map<String, AttributeValue> prefix = Map.of(":prefix",
        AttributeValue.fromS("WS#" + workspace + "#"));
    for (Map<String, AttributeValue> item : scan(prefix)) {
      Map<String, AttributeValue> key = Map.of("pk", item.get("pk"), "sk",
          item.get("sk"));
      awaited(dynamo.deleteItem(
          delete -> delete.tableName(FlociProfile.TABLE).key(key)));
    }
  }

  @Test
  void pagesTheHistoryFromTheMostRecentAndBreaksTiesByTheEventId() {
    String board = send("POST", "/boards", Map.of("name", "Histórico"), 201)
        .getString("id");
    String todo = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    String doing = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "Fazendo"), 201).getString("id");
    send("PUT", "/boards/" + board + "/columns/" + doing + "/wip-limit",
        Map.of("limit", 1, "strict", false), 200);
    send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", doing, "title", "Ocupa a vaga"), 201);
    String card = send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", todo, "title", "Com histórico"), 201)
        .getString("id");
    String moveKey = UUID.randomUUID().toString();
    send("POST", "/cards/" + card + "/moves", Map.of("columnId", doing), 200,
        moveKey);
    for (int index = 1; index <= CHECKLIST_ITEMS; index++) {
      send("POST", "/cards/" + card + "/checklist",
          Map.of("text", "Item " + index), 200);
    }

    JsonPath firstPage = read("/cards/" + card + "/activity");
    JsonPath secondPage = read("/cards/" + card + "/activity?cursor="
        + firstPage.getString("nextCursor"));

    assertEquals(20, firstPage.getList("items").size());
    assertEquals("card.checklist-changed.v1",
        firstPage.getString("items[0].type"));
    assertEquals(CHECKLIST_ITEMS, firstPage.getInt("items[0].body.total"));
    assertNull(secondPage.getString("nextCursor"));
    List<Map<String, Object>> rest = secondPage.getList("items");
    assertEquals(3, rest.size());
    assertEquals("card.created.v1", rest.get(2).get("type"));
    Map<String, Object> first = rest.get(0);
    Map<String, Object> second = rest.get(1);
    assertEquals(first.get("occurredAt"), second.get("occurredAt"));
    assertTrue(((String) first.get("eventId"))
        .compareTo((String) second.get("eventId")) > 0);
    assertEquals(List.of("card.moved.v1", "card.wip-limit-exceeded.v1"),
        sortedTypes(first, second));
    assertEquals(moveKey, first.get("causationId"));
    assertEquals(first.get("correlationId"), second.get("correlationId"));
    assertEquals("p-floci", first.get("actor"));
    List<Map<String, Object>> all = new ArrayList<>(
        firstPage.getList("items"));
    all.addAll(rest);
    assertMostRecentFirst(all);
  }

  @Test
  void keepsTheLegacyFieldsAtTheCapAcrossTheOtherWrites() {
    String board = send("POST", "/boards", Map.of("name", "Transição"), 201)
        .getString("id");
    String todo = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    String doing = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "Fazendo"), 201).getString("id");
    String card = send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", todo, "title", "Com processo"), 201)
        .getString("id");
    String run = "x".repeat(128 * 1024 - 10);
    String bindings = "y".repeat(256 * 1024 - 10);

    send("PUT", "/cards/" + card + "/legacy-process", Map.of("run", run), 200);
    send("PUT", "/cards/" + card + "/legacy-step-of",
        Map.of("cardId", "c-1", "tokenId", "t-1"), 200);
    send("PUT", "/boards/" + board + "/legacy-bindings",
        Map.of("run", bindings), 200);
    send("POST", "/cards/" + card + "/moves", Map.of("columnId", doing), 200);
    String revision = read("/boards/" + board).getString("revision");
    send("PATCH", "/boards/" + board, Map.of("name", "Transição 2"), 200,
        null, revision);

    JsonPath read = read("/cards/" + card);
    assertEquals(run, read.getString("legacyProcess.run"));
    assertEquals("t-1", read.getString("legacyStepOf.tokenId"));
    assertEquals(run, read("/boards/" + board + "/cards?columnId=" + doing)
        .getString("items[0].legacyProcess.run"));
    assertEquals(bindings,
        read("/boards/" + board).getString("legacyBindings.run"));
    List<String> types = read("/cards/" + card + "/activity")
        .getList("items.type");
    assertFalse(types.stream().anyMatch(type -> type.contains("legacy")));

    send("DELETE", "/boards/" + board + "/legacy-bindings", Map.of(), 200);
    assertNull(read("/boards/" + board).get("legacyBindings"));
  }

  private static List<String> sortedTypes(Map<String, Object> first,
      Map<String, Object> second) {
    List<String> types = new ArrayList<>(
        List.of((String) first.get("type"), (String) second.get("type")));
    types.sort(String::compareTo);
    return types;
  }

  private static void assertMostRecentFirst(List<Map<String, Object>> items) {
    for (int index = 1; index < items.size(); index++) {
      Map<String, Object> newer = items.get(index - 1);
      Map<String, Object> older = items.get(index);
      Instant newerAt = Instant.parse((String) newer.get("occurredAt"));
      Instant olderAt = Instant.parse((String) older.get("occurredAt"));
      boolean ordered = newerAt.isAfter(olderAt)
          || newerAt.equals(olderAt) && ((String) newer.get("eventId"))
              .compareTo((String) older.get("eventId")) > 0;
      assertTrue(ordered, "fora de ordem: " + newer + " antes de " + older);
    }
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected) {
    return send(method, path, body, expected, null, null);
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected, String key) {
    return send(method, path, body, expected, key, null);
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected, String key, String ifMatch) {
    String idempotencyKey = key == null ? UUID.randomUUID().toString() : key;
    var request = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", idempotencyKey);
    if (ifMatch != null) {
      request = request.header("If-Match", ifMatch);
    }
    if (!body.isEmpty()) {
      request = request.body(body);
    }
    Response response = request.request(method,
        "/v1/workspaces/" + workspace + path);
    assertEquals(expected, response.statusCode(), response.asString());
    return response.asString().isEmpty()
        ? new JsonPath("{}")
        : response.jsonPath();
  }

  private JsonPath read(String path) {
    Response response = given().get("/v1/workspaces/" + workspace + path);
    assertEquals(200, response.statusCode(), response.asString());
    return response.jsonPath();
  }

  private List<Map<String, AttributeValue>> scan(
      Map<String, AttributeValue> values) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    Map<String, AttributeValue> start = null;
    do {
      ScanRequest request = ScanRequest.builder()
          .tableName(FlociProfile.TABLE)
          .filterExpression("begins_with(pk, :prefix)")
          .expressionAttributeValues(values).exclusiveStartKey(start)
          .consistentRead(true).build();
      ScanResponse page = awaited(dynamo.scan(request));
      items.addAll(page.items());
      start = page.hasLastEvaluatedKey() && !page.lastEvaluatedKey().isEmpty()
          ? page.lastEvaluatedKey()
          : null;
    } while (start != null);
    return items;
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }
}
