package dev.playground.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * O pai, os filhos, os bloqueadores e as barreiras gravados na tabela do
 * Floci, com as condições que o DynamoDB confere de verdade: o pai gravado
 * na transação do filho com a contagem por coluna, a conferência da revisão
 * do bloqueador sem gravá-lo e a conversão do item do checklist, que grava o
 * pai e o filho juntos.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociHierarchyTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final List<String> PERMISSIONS = List.of("boards:read",
      "boards:create", "boards:update", "boards:delete");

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
  void holdsTheParentUntilItsChildrenAndBlockersAreDone() {
    String board = send("POST", "/boards", Map.of("name", "Mudança"), 201)
        .getString("id");
    String todo = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    String done = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "Feito"), 201).getString("id");
    send("PUT", "/boards/" + board + "/done-column",
        Map.of("columnId", done), 200);
    send("PUT", "/boards/" + board + "/rules/parentWaitsChildren", Map.of(),
        200);
    send("PUT", "/boards/" + board + "/rules/doneWaitsBlockers", Map.of(),
        200);
    String parent = createCard(board, todo, "Mudar", null);
    String child = createCard(board, todo, "Encaixotar", parent);
    String blocker = createCard(board, todo, "Alugar caminhão", null);
    send("PUT", "/cards/" + parent + "/blockers/" + blocker, Map.of(), 200);

    send("POST", "/cards/" + parent + "/moves", Map.of("columnId", done),
        409);
    send("POST", "/cards/" + child + "/moves", Map.of("columnId", done), 200);
    assertEquals(1, read("/cards/" + parent).getInt("children.done"));
    send("POST", "/cards/" + parent + "/moves", Map.of("columnId", done),
        409);
    send("POST", "/cards/" + blocker + "/moves", Map.of("columnId", done),
        200);

    JsonPath moved = send("POST", "/cards/" + parent + "/moves",
        Map.of("columnId", done), 200);
    assertEquals(done, moved.getString("columnId"));
    assertEquals(1, moved.getInt("children.total"));
    assertEquals(List.of(blocker), moved.getList("blockedBy"));
  }

  @Test
  void convertsAChecklistItemAndMovesTheChildBetweenParents() {
    String board = send("POST", "/boards", Map.of("name", "Reforma"), 201)
        .getString("id");
    String todo = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    String paint = createCard(board, todo, "Pintar", null);
    String floor = createCard(board, todo, "Trocar o piso", null);
    String item = send("POST", "/cards/" + paint + "/checklist",
        Map.of("text", "Comprar tinta"), 200).getString("checklist[0].id");

    JsonPath converted = send("POST",
        "/cards/" + paint + "/checklist/" + item + "/convert", Map.of(), 201);
    String child = converted.getString("id");
    send("PUT", "/cards/" + child + "/parent", Map.of("parentId", floor),
        200);

    assertEquals("Comprar tinta", converted.getString("title"));
    assertEquals(List.of(), read("/cards/" + paint).getList("checklist"));
    assertEquals(0, read("/cards/" + paint).getInt("children.total"));
    assertEquals(1, read("/cards/" + floor).getInt("children.total"));
    send("DELETE", "/cards/" + child + "/parent", Map.of(), 200);
    assertEquals(0, read("/cards/" + floor).getInt("children.total"));
  }

  private String createCard(String board, String column, String title,
      String parent) {
    Map<String, Object> body = parent == null
        ? Map.of("columnId", column, "title", title)
        : Map.of("columnId", column, "title", title, "parentId", parent);
    return send("POST", "/boards/" + board + "/cards", body, 201)
        .getString("id");
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected) {
    return send(method, path, body, expected, null);
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected, String ifMatch) {
    var request = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", UUID.randomUUID().toString());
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
