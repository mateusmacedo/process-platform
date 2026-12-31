package dev.processplatform.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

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

import dev.processplatform.board.adapters.out.rest.AccessClient;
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
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

/**
 * As etiquetas, o prazo, o checklist e os comentários gravados e lidos na
 * tabela do Floci, com as expressões que o DynamoDB confere de verdade: a
 * atualização do quadro que grava e apaga o catálogo, o cartão com lista e
 * booleano, a consulta dos comentários com filtro e a remoção condicional.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociCardExtrasTest {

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
  void keepsLabelsDueChecklistAndCommentsInTheTable() {
    String board = send("POST", "/boards", Map.of("name", "Extras"), 201)
        .getString("id");
    String column = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    String label = send("POST", "/boards/" + board + "/labels",
        Map.of("name", "Urgente", "color", "danger"), 201).getString("id");
    String card = send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", column, "title", "Comprar café"), 201)
        .getString("id");
    String path = "/cards/" + card;
    String removedComment = fillTheExtras(path, label);

    JsonPath read = read(path);
    assertEquals(List.of(label), read.getList("labelIds"));
    assertEquals("2026-12-10", read.getString("dueDate"));
    assertTrue(read.getBoolean("dueDone"));
    assertEquals(List.of(true), read.getList("checklist.done"));
    assertEquals(List.of("Chegou"), read(path + "/comments")
        .getList("items.text"));

    String revision = read("/boards/" + board).getString("revision");
    send("PATCH", "/boards/" + board + "/labels/" + label,
        Map.of("name", "Prioridade"), 200, revision);
    assertEquals(List.of("Prioridade"),
        read("/boards/" + board).getList("labels.name"));
    String renamed = read("/boards/" + board).getString("revision");
    send("DELETE", "/boards/" + board + "/labels/" + label, Map.of(), 204,
        renamed);

    assertEquals(List.of(), read("/boards/" + board).getList("labels"));
    assertEquals(List.of(), read(path).getList("labelIds"));
    send("DELETE", path + "/comments/" + removedComment, Map.of(), 404, "1");
  }

  /**
   * Põe no cartão a etiqueta, o prazo concluído, um item marcado no checklist
   * e dois comentários, e remove o primeiro, cujo id devolve.
   */
  private String fillTheExtras(String path, String label) {
    send("PUT", path + "/labels/" + label, Map.of(), 200);
    send("PUT", path + "/due", Map.of("date", "2026-12-10"), 200);
    send("POST", path + "/due/complete", Map.of(), 200);
    String item = send("POST", path + "/checklist", Map.of("text", "Cotar"),
        200).getString("checklist[0].id");
    send("POST", path + "/checklist/" + item + "/check", Map.of(), 200);
    String first = send("POST", path + "/comments",
        Map.of("text", "Pedi orçamento"), 201).getString("id");
    send("POST", path + "/comments", Map.of("text", "Chegou"), 201);
    send("DELETE", path + "/comments/" + first, Map.of(), 204, "1");
    return first;
  }

  @Test
  void pagesTheCommentsFromTheOldest() {
    String board = send("POST", "/boards", Map.of("name", "Comentários"), 201)
        .getString("id");
    String column = send("POST", "/boards/" + board + "/columns",
        Map.of("name", "A fazer"), 201).getString("id");
    String card = send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", column, "title", "Muitos comentários"), 201)
        .getString("id");
    for (int index = 1; index <= 21; index++) {
      send("POST", "/cards/" + card + "/comments",
          Map.of("text", "Comentário " + index), 201);
    }

    JsonPath firstPage = read("/cards/" + card + "/comments");
    JsonPath secondPage = read("/cards/" + card + "/comments?cursor="
        + firstPage.getString("nextCursor"));

    assertEquals(20, firstPage.getList("items").size());
    assertEquals("Comentário 1", firstPage.getString("items[0].text"));
    assertEquals(List.of("Comentário 21"), secondPage.getList("items.text"));
    assertNull(secondPage.getString("nextCursor"));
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
