package dev.processplatform.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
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
 * A relação entre cartões de dois quadros gravada na tabela do Floci, com as
 * condições que o DynamoDB confere de verdade: as duas pontas, com os fatos e
 * o histórico de cada uma, numa transação, e nenhuma quando a segunda ponta
 * mudou desde a leitura.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociRelationsTest {

  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final List<String> PERMISSIONS = List.of("boards:read",
      "boards:create", "boards:update", "boards:delete");
  private static final String ADDED = "card.relation-added.v1";

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  DynamoDbAsyncClient dynamo;

  @Inject
  Cards cards;

  @Inject
  Boards boards;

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
    for (Map<String, AttributeValue> item : itemsOfTheWorkspace()) {
      Map<String, AttributeValue> key = Map.of("pk", item.get("pk"), "sk",
          item.get("sk"));
      awaited(dynamo.deleteItem(
          delete -> delete.tableName(FlociProfile.TABLE).key(key)));
    }
  }

  @Test
  void writesBothEndsWithTheirFactsAndHistoryAndRemovesBoth() {
    String purchases = board("Compras");
    String people = board("Pessoas");
    String notebook = card(purchases, "Notebook");
    String hiring = card(people, "Admissão");

    JsonPath related = send("PUT",
        "/cards/" + notebook + "/relations/" + hiring, 200);

    assertEquals(List.of(hiring), related.getList("relatedCardIds"));
    assertEquals(List.of(notebook),
        read("/cards/" + hiring).getList("relatedCardIds"));
    JsonPath listed = read("/cards/" + notebook + "/relations");
    assertEquals(hiring, listed.getString("items[0].cardId"));
    assertEquals("Pessoas", listed.getString("items[0].boardName"));
    assertEquals(2, count("EVENT", ADDED));
    assertEquals(2, count("ACTIVITY#", ADDED));

    send("DELETE", "/cards/" + hiring + "/relations/" + notebook, 200);

    assertEquals(List.of(),
        read("/cards/" + notebook).getList("relatedCardIds"));
    assertEquals(List.of(),
        read("/cards/" + hiring).getList("relatedCardIds"));
    assertEquals(2, count("EVENT", "card.relation-removed.v1"));
  }

  @Test
  void writesNeitherEndWhenTheSecondChangedSinceTheRead() {
    String purchases = board("Compras");
    String people = board("Pessoas");
    String notebook = card(purchases, "Notebook");
    String hiring = card(people, "Admissão");
    WorkspaceId space = new WorkspaceId(workspace);
    Card notebookRead = awaited(cards.find(space, new CardId(notebook)));
    Card hiringRead = awaited(cards.find(space, new CardId(hiring)));
    Board purchasesBoard = awaited(boards.find(space, new BoardId(purchases)));
    Board peopleBoard = awaited(boards.find(space, new BoardId(people)));
    send("PATCH", "/cards/" + hiring, Map.of("title", "Admissão: Marina"),
        200, "\"" + hiringRead.revision().value() + "\"");
    Set<String> before = keysOfTheWorkspace();
    Actor actor = Actor.of(new PersonId("p-floci"));
    RelationChange link = RelationChange.link(notebookRead, purchasesBoard,
        hiringRead, peopleBoard,
        new Authorship(space, actor, Instant.now()));
    CommandContext context = new CommandContext(actor,
        new IdempotencyKey(UUID.randomUUID().toString()), "hash-floci",
        "correlation-floci");

    Uni<?> pending = cards.relate(space, link, context);
    BoardError refused = assertThrows(BoardError.class, () -> awaited(pending));

    assertEquals(BoardError.Code.PRECONDITION_FAILED, refused.code());
    assertEquals(before, keysOfTheWorkspace());
    Card notebookAfter = awaited(cards.find(space, new CardId(notebook)));
    assertTrue(notebookAfter.relations().isEmpty());
    assertEquals(notebookRead.revision(), notebookAfter.revision());
    assertFalse(awaited(cards.find(space, new CardId(hiring))).relations()
        .contains(new CardId(notebook)));
    assertEquals(0, count("EVENT", ADDED));
  }

  private String board(String name) {
    String board = send("POST", "/boards", Map.of("name", name), 201)
        .getString("id");
    send("POST", "/boards/" + board + "/columns", Map.of("name", "A fazer"),
        201);
    return board;
  }

  private String card(String board, String title) {
    String column = read("/boards/" + board).getString("columns[0].id");
    return send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", column, "title", title), 201).getString("id");
  }

  private long count(String sortPrefix, String type) {
    long found = 0;
    for (Map<String, AttributeValue> item : itemsOfTheWorkspace()) {
      boolean inRange = item.get("sk").s().startsWith(sortPrefix);
      AttributeValue itemType = item.get("type");
      if (inRange && itemType != null && type.equals(itemType.s())) {
        found++;
      }
    }
    return found;
  }

  private Set<String> keysOfTheWorkspace() {
    Set<String> keys = new HashSet<>();
    for (Map<String, AttributeValue> item : itemsOfTheWorkspace()) {
      keys.add(item.get("pk").s() + "|" + item.get("sk").s() + "|"
          + item.getOrDefault("revision", AttributeValue.fromN("0")).n());
    }
    return keys;
  }

  private JsonPath send(String method, String path, int expected) {
    return send(method, path, Map.of(), expected);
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

  private List<Map<String, AttributeValue>> itemsOfTheWorkspace() {
    Map<String, AttributeValue> values = Map.of(":prefix",
        AttributeValue.fromS("WS#" + workspace + "#"));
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

  private static <T> T awaited(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }
}
