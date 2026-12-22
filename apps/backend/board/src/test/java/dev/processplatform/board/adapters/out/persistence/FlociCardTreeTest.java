package dev.processplatform.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

/**
 * Arquivar, restaurar e copiar a maior árvore que cabe numa transação, contra
 * o Floci: as expressões e o número de ações que o DynamoDB simulado não
 * confere ({@link TransactionMeter}), o índice dos filhos e o arquivo do
 * quadro no {@code gsi1}, com os prazos do
 * {@link FlociLongTransactionsProfile}.
 */
@QuarkusTest
@TestProfile(FlociLongTransactionsProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociCardTreeTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final List<String> PERMISSIONS = List.of("boards:read",
      "boards:create", "boards:update", "boards:delete");
  private static final int TRANSACTION_ACTIONS_MAX = 100;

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
  void archivesAndRestoresTheLargestTreeInOneTransaction() {
    String board = createBoard("Mudança");
    String todo = createColumn(board, "A fazer");
    String doing = createColumn(board, "Fazendo");
    String root = createCard(board, todo, "Mudança", null);
    List<String> children = new ArrayList<>();
    for (int index = 0; index < 19; index++) {
      String column = index % 2 == 0 ? todo : doing;
      children.add(createCard(board, column, "Item " + index, root));
    }
    assertEquals(19, childLinks(root).size());

    TransactionMeter.reset();
    JsonPath archived = send("POST", "/cards/" + root + "/archive", 200);
    int archiveActions = TransactionMeter.largest();

    assertEquals(root, archived.getString("archived.rootId"));
    assertTheTreeIsArchived(board, root, children.get(0), todo, doing);

    TransactionMeter.reset();
    JsonPath restored = send("POST", "/cards/" + root + "/restore", 200);
    int restoreActions = TransactionMeter.largest();

    assertNull(restored.get("archived"));
    assertEquals(19, restored.getInt("children.total"));
    assertEquals(11, columnCards(board, todo).size());
    assertEquals(9, columnCards(board, doing).size());
    assertTrue(read("/boards/" + board + "/archive").getList("items")
        .isEmpty());
    System.out.printf("árvore de 20 cartões: arquivar com %d ações,"
        + " restaurar com %d%n", archiveActions, restoreActions);
    assertTrue(archiveActions <= TRANSACTION_ACTIONS_MAX);
    assertTrue(restoreActions <= TRANSACTION_ACTIONS_MAX);

    createCard(board, todo, "Sobra", root);
    send("POST", "/cards/" + root + "/archive", 409);
  }

  @Test
  void copiesTheLargestTreeWithNewNumbersAndChildLinks() {
    String board = createBoard("Reforma");
    String todo = createColumn(board, "A fazer");
    String doing = createColumn(board, "Fazendo");
    String house = createCard(board, todo, "Casa", null);
    String root = createCard(board, todo, "Pintar", house);
    for (int index = 0; index < 9; index++) {
      String column = index % 2 == 0 ? todo : doing;
      createCard(board, column, "Parede " + index, root);
    }

    TransactionMeter.reset();
    JsonPath copy = send("POST", "/cards/" + root + "/copies", 201);
    int copyActions = TransactionMeter.largest();

    String copyId = copy.getString("id");
    assertEquals("Pintar (cópia)", copy.getString("title"));
    assertEquals(12, copy.getInt("number"));
    assertEquals(house, copy.getString("parentId"));
    assertEquals(9, copy.getInt("children.total"));
    assertEquals(9, childLinks(copyId).size());
    assertTrue(childLinks(house).contains(copyId));
    assertEquals(2, read("/cards/" + house).getInt("children.total"));
    assertEquals(13, columnCards(board, todo).size());
    System.out.printf("árvore de 10 cartões: copiar com %d ações%n",
        copyActions);
    assertTrue(copyActions <= TRANSACTION_ACTIONS_MAX);
  }

  @Test
  void releasesTheRestoredCardFromAnArchivedParent() {
    String board = createBoard("Escritório");
    String todo = createColumn(board, "A fazer");
    String parent = createCard(board, todo, "Escritório", null);
    String child = createCard(board, todo, "Cadeiras", parent);
    send("POST", "/cards/" + child + "/archive", 200);
    send("POST", "/cards/" + parent + "/archive", 200);

    JsonPath restored = send("POST", "/cards/" + child + "/restore", 200);

    assertNull(restored.get("parentId"));
    assertFalse(childLinks(parent).contains(child));
    assertEquals(List.of(parent),
        read("/boards/" + board + "/archive").getList("items.id"));
  }

  /**
   * O filho aponta para a raiz arquivada, só a raiz aparece no arquivo do
   * quadro e as duas colunas ficam sem cartões.
   */
  private void assertTheTreeIsArchived(String board, String root,
      String child, String todo, String doing) {
    assertEquals(root, read("/cards/" + child).getString("archived.rootId"));
    assertEquals(List.of(root),
        read("/boards/" + board + "/archive").getList("items.id"));
    assertTrue(columnCards(board, todo).isEmpty());
    assertTrue(columnCards(board, doing).isEmpty());
  }

  private String createBoard(String name) {
    return send("POST", "/boards", Map.of("name", name), 201).getString("id");
  }

  private String createColumn(String board, String name) {
    return send("POST", "/boards/" + board + "/columns", Map.of("name", name),
        201).getString("id");
  }

  private String createCard(String board, String column, String title,
      String parent) {
    Map<String, Object> body = parent == null
        ? Map.of("columnId", column, "title", title)
        : Map.of("columnId", column, "title", title, "parentId", parent);
    return send("POST", "/boards/" + board + "/cards", body, 201)
        .getString("id");
  }

  private List<Object> columnCards(String board, String column) {
    return read("/boards/" + board + "/cards?columnId=" + column)
        .getList("items");
  }

  /** Os ids do índice dos filhos do cartão, lidos direto da tabela. */
  private List<String> childLinks(String card) {
    QueryRequest request = QueryRequest.builder()
        .tableName(FlociProfile.TABLE)
        .keyConditionExpression("pk = :pk and begins_with(sk, :child)")
        .expressionAttributeValues(Map.of(":pk",
            AttributeValue.fromS("WS#" + workspace + "#CARD#" + card),
            ":child", AttributeValue.fromS("CHILD#")))
        .consistentRead(true).build();
    List<String> ids = new ArrayList<>();
    for (Map<String, AttributeValue> item : awaited(dynamo.query(request))
        .items()) {
      ids.add(item.get("childId").s());
    }
    return ids;
  }

  private JsonPath send(String method, String path, int expected) {
    return send(method, path, Map.of(), expected);
  }

  private JsonPath send(String method, String path, Map<String, Object> body,
      int expected) {
    var request = given().contentType(ContentType.JSON)
        .header("Idempotency-Key", UUID.randomUUID().toString());
    if (!body.isEmpty()) {
      request = request.body(body);
    }
    Response response = request.request(method,
        "/v1/workspaces/" + workspace + path);
    assertEquals(expected, response.statusCode(), response.asString());
    return response.jsonPath();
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
