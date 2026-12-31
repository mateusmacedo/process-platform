package dev.processplatform.board.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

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
 * Concorrência de verdade, contra a tabela do Floci (ADR 0032 e ADR 0037):
 * pedidos simultâneos pela última vaga de uma coluna de limite rígido, a
 * repetição da mesma {@code Idempotency-Key}, em sequência e ao mesmo tempo, e
 * uma leva de movimentos para a mesma coluna. Cada cenário imprime a disputa
 * medida pelo {@link TransactionMeter}.
 *
 * <p>
 * NOTE: roda só no {@code flociTest}, com o Floci no ar; cada teste usa um
 * workspace novo e apaga o que gravou.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-floci")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-floci")})
class FlociConcurrencyTest {

  private static final int ROUNDS = 10;
  private static final int CROWD = 4;
  private static final Duration PATIENCE = Duration.ofSeconds(30);
  private static final String IDEMPOTENCY_KEY = "Idempotency-Key";
  private static final String MOVED = "card.moved.v1";
  private static final List<String> PERMISSIONS = List.of("boards:read",
      "boards:create", "boards:update", "boards:delete");

  /** Uma resposta lida por inteiro na thread que fez o pedido. */
  private record Answer(int status, String body, String etag, long millis) {

    String errorCode() {
      return JsonPath.from(body).getString("error.code");
    }

    String outcome() {
      return status >= 400
          ? status + " " + errorCode()
          : Integer.toString(status);
    }
  }

  /** Os pedidos de uma rodada, na ordem em que foram feitos, e a disputa. */
  private record Race(List<Answer> answers, Map<String, Long> meter) {

    List<Integer> statuses() {
      return answers.stream().map(Answer::status).sorted().toList();
    }

    Answer first() {
      return answers.get(0);
    }

    Answer second() {
      return answers.get(1);
    }

    boolean hadCanceledWrite() {
      return meter.getOrDefault(TransactionMeter.CANCELED, 0L) > 0;
    }
  }

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  DynamoDbAsyncClient dynamo;

  private String workspace;
  private String board;
  private final List<Answer> measured = new ArrayList<>();
  private final Map<String, Long> contention = new TreeMap<>();

  @BeforeEach
  void openBoardInFreshWorkspace() {
    requireFlociTable();
    workspace = "w-floci-" + UUID.randomUUID();
    AccessClient.Me person = new AccessClient.Me("p-floci",
        List.of(new AccessClient.JoinedWorkspace(workspace, PERMISSIONS)));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(person));
    board = idOf(send("POST", "/boards", Map.of("name", "Disputa " + workspace),
        201));
  }

  @AfterEach
  void removeWhatTheTestWrote() {
    if (workspace == null) {
      return;
    }
    String prefix = "WS#" + workspace + "#";
    for (Map<String, AttributeValue> item : scan(
        "begins_with(pk, :prefix)", Map.of(":prefix", text(prefix)))) {
      Map<String, AttributeValue> key = Map.of("pk", item.get("pk"), "sk",
          item.get("sk"));
      awaited(dynamo.deleteItem(
          delete -> delete.tableName(FlociProfile.TABLE).key(key)));
    }
  }

  @Test
  void admitsOnlyOneOfTwoSimultaneousMovesIntoTheLastSlot() throws Exception {
    String todo = addColumn("A fazer");
    int refusedAfterCanceledWrite = 0;
    for (int round = 0; round < ROUNDS; round++) {
      String doing = addColumn("Fazendo " + round);
      limitTo(doing, 2);
      assertEquals(200,
          move(addCard(todo, "Já na coluna " + round), doing, newKey())
              .status());
      String left = addCard(todo, "Esquerda " + round);
      String right = addCard(todo, "Direita " + round);

      Race race = race(List.of(() -> move(left, doing, newKey()),
          () -> move(right, doing, newKey())));

      assertEquals(List.of(200, 409), race.statuses());
      String loser = race.first().status() == 409 ? left : right;
      Answer refused = race.first().status() == 409
          ? race.first()
          : race.second();
      assertEquals("column_wip_limit", refused.errorCode());
      assertEquals(2, occupancyOf(doing));
      assertEquals(todo, columnOf(loser));
      if (race.hadCanceledWrite()) {
        refusedAfterCanceledWrite++;
      }
    }
    report("last slot of a strict limit", 2, "refused after a canceled write "
        + refusedAfterCanceledWrite + "/" + ROUNDS);
  }

  @Test
  void repeatsTheRecordedAnswerWithoutWritingAgain() {
    String todo = addColumn("A fazer");
    String doing = addColumn("Fazendo");
    limitTo(doing, 1);
    String coffee = addCard(todo, "Comprar café");
    String key = newKey();
    Answer first = move(coffee, doing, key);
    long writes = TransactionMeter.snapshot().get(TransactionMeter.SENT);

    Answer again = move(coffee, doing, key);

    assertEquals(200, first.status());
    assertEquals(first.status(), again.status());
    assertEquals(first.body(), again.body());
    assertEquals(first.etag(), again.etag());
    assertEquals(writes,
        TransactionMeter.snapshot().get(TransactionMeter.SENT));
    assertEquals(1, movedFacts(coffee));
    assertEquals(1, eventsCausedBy(key));
    assertEquals(1, occupancyOf(doing));
  }

  @Test
  void refusesTheSameKeyForAnotherRequest() {
    String todo = addColumn("A fazer");
    String doing = addColumn("Fazendo");
    String coffee = addCard(todo, "Comprar café");
    String key = newKey();
    assertEquals(200, move(coffee, doing, key).status());

    Answer reused = move(coffee, todo, key);

    assertEquals(409, reused.status());
    assertEquals("idempotency_key_reused", reused.errorCode());
    assertEquals(doing, columnOf(coffee));
    assertEquals(1, movedFacts(coffee));
  }

  @Test
  void neverClosesABlockerCycleWithTwoCrossedRequests() throws Exception {
    String todo = addColumn("A fazer");
    for (int round = 0; round < ROUNDS; round++) {
      String first = addCard(todo, "Primeiro " + round);
      String second = addCard(todo, "Segundo " + round);

      Race race = race(List.of(() -> block(first, second),
          () -> block(second, first)));

      assertEquals(List.of(200, 409), race.statuses());
    }
    report("crossed blockers at the same time", 2, "one blocker per pair");
  }

  @Test
  void answersSimultaneousRequestsWithTheSameKeyOnce() throws Exception {
    String todo = addColumn("A fazer");
    String doing = addColumn("Fazendo");
    for (int round = 0; round < ROUNDS; round++) {
      String card = addCard(todo, "Repetido " + round);
      String key = newKey();

      Race race = race(List.of(() -> move(card, doing, key),
          () -> move(card, doing, key)));

      assertEquals(List.of(200, 200), race.statuses());
      assertEquals(race.first().body(), race.second().body());
      assertEquals(race.first().etag(), race.second().etag());
      assertEquals(1, movedFacts(card));
      assertEquals(1, eventsCausedBy(key));
    }
    assertEquals(ROUNDS, occupancyOf(doing));
    assertEquals(0, occupancyOf(todo));
    report("same key at the same time", 2, "one move per key");
  }

  @Test
  void keepsTheCountsRightUnderACrowdOfMovesIntoOneColumn() throws Exception {
    String todo = addColumn("A fazer");
    int admitted = 0;
    for (int round = 0; round < ROUNDS; round++) {
      String doing = addColumn("Leva " + round);
      List<String> cards = new ArrayList<>();
      List<Supplier<Answer>> moves = new ArrayList<>();
      for (int index = 0; index < CROWD; index++) {
        String card = addCard(todo, "Leva " + round + "." + index);
        cards.add(card);
        moves.add(() -> move(card, doing, newKey()));
      }

      Race race = race(moves);

      int admittedNow = 0;
      for (int index = 0; index < CROWD; index++) {
        Answer answer = race.answers().get(index);
        boolean moved = answer.status() == 200;
        assertTrue(moved || "conflict".equals(answer.errorCode()),
            answer.body());
        assertEquals(moved ? doing : todo, columnOf(cards.get(index)));
        admittedNow += moved ? 1 : 0;
      }
      assertEquals(admittedNow, occupancyOf(doing));
      admitted += admittedNow;
    }
    assertEquals(ROUNDS * CROWD - admitted, occupancyOf(todo));
    report("crowd into one column", CROWD,
        "moved " + admitted + "/" + ROUNDS * CROWD);
  }

  private Race race(List<Supplier<Answer>> requests) throws Exception {
    Map<String, Long> before = TransactionMeter.snapshot();
    CountDownLatch signal = new CountDownLatch(1);
    List<Answer> answers = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(requests.size())) {
      List<Future<Answer>> pending = new ArrayList<>();
      for (Supplier<Answer> request : requests) {
        pending.add(pool.submit(afterSignal(signal, request)));
      }
      signal.countDown();
      for (Future<Answer> answer : pending) {
        answers.add(answer.get(PATIENCE.toSeconds(), TimeUnit.SECONDS));
      }
    }
    Map<String, Long> meter = difference(before, TransactionMeter.snapshot());
    measured.addAll(answers);
    meter.forEach((name, count) -> contention.merge(name, count, Long::sum));
    return new Race(answers, meter);
  }

  private static Callable<Answer> afterSignal(CountDownLatch signal,
      Supplier<Answer> request) {
    return () -> {
      signal.await();
      return request.get();
    };
  }

  private static Map<String, Long> difference(Map<String, Long> before,
      Map<String, Long> after) {
    Map<String, Long> grown = new HashMap<>();
    after.forEach((name, count) -> {
      long added = count - before.getOrDefault(name, 0L);
      if (added > 0) {
        grown.put(name, added);
      }
    });
    return grown;
  }

  private void report(String scenario, int perRound, String detail) {
    Map<String, Long> outcomes = new TreeMap<>();
    List<Long> latencies = new ArrayList<>();
    for (Answer answer : measured) {
      outcomes.merge(answer.outcome(), 1L, Long::sum);
      latencies.add(answer.millis());
    }
    latencies.sort(Long::compare);
    long writes = contention.getOrDefault(TransactionMeter.SENT, 0L);
    long canceled = contention.getOrDefault(TransactionMeter.CANCELED, 0L);
    Map<String, Long> reasons = new TreeMap<>(contention);
    reasons.remove(TransactionMeter.SENT);
    reasons.remove(TransactionMeter.CANCELED);
    System.out.printf(
        "[floci] %s: %d rounds of %d requests; answers %s; writes %d,"
            + " canceled %d %s; %s; latency p50 %d ms, max %d ms%n",
        scenario, ROUNDS, perRound, outcomes, writes, canceled, reasons,
        detail, latencies.get(latencies.size() / 2),
        latencies.get(latencies.size() - 1));
  }

  private String addColumn(String name) {
    return idOf(send("POST", "/boards/" + board + "/columns",
        Map.of("name", name), 201));
  }

  private void limitTo(String column, int limit) {
    send("PUT", "/boards/" + board + "/columns/" + column + "/wip-limit",
        Map.of("limit", limit, "strict", true), 200);
  }

  private String addCard(String column, String title) {
    return idOf(send("POST", "/boards/" + board + "/cards",
        Map.of("columnId", column, "title", title), 201));
  }

  private Answer move(String card, String column, String key) {
    return request("POST", "/cards/" + card + "/moves",
        Map.of("columnId", column), key);
  }

  private Answer block(String card, String blocker) {
    return request("PUT", "/cards/" + card + "/blockers/" + blocker, Map.of(),
        newKey());
  }

  private Answer send(String method, String path, Map<String, Object> body,
      int expected) {
    Answer answer = request(method, path, body, newKey());
    assertEquals(expected, answer.status(), answer.body());
    return answer;
  }

  private Answer request(String method, String path, Map<String, Object> body,
      String key) {
    long began = System.nanoTime();
    Response response = given().contentType(ContentType.JSON)
        .header(IDEMPOTENCY_KEY, key).body(body)
        .request(method, "/v1/workspaces/" + workspace + path);
    long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began);
    return new Answer(response.statusCode(), response.asString(),
        response.header("ETag"), millis);
  }

  private JsonPath read(String path) {
    Response response = given().get("/v1/workspaces/" + workspace + path);
    assertEquals(200, response.statusCode(), response.asString());
    return response.jsonPath();
  }

  private int occupancyOf(String column) {
    return read("/boards/" + board)
        .getInt("columns.find { it.id == '" + column + "' }.cardCount");
  }

  private String columnOf(String card) {
    return read("/cards/" + card).getString("columnId");
  }

  private int movedFacts(String card) {
    String partition = "WS#" + workspace + "#CARD#" + card;
    QueryRequest query = QueryRequest.builder().tableName(FlociProfile.TABLE)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :activity)")
        .filterExpression("#type = :moved")
        .expressionAttributeNames(Map.of("#type", "type"))
        .expressionAttributeValues(Map.of(":pk", text(partition), ":activity",
            text("ACTIVITY#"), ":moved", text(MOVED)))
        .consistentRead(true).build();
    return awaited(dynamo.query(query)).items().size();
  }

  private int eventsCausedBy(String key) {
    String outbox = "WS#" + workspace + "#OUTBOX#";
    return scan("begins_with(pk, :outbox) AND causationId = :key",
        Map.of(":outbox", text(outbox), ":key", text(key))).size();
  }

  private List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    Map<String, AttributeValue> start = null;
    do {
      ScanRequest request = ScanRequest.builder()
          .tableName(FlociProfile.TABLE).filterExpression(filter)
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

  private void requireFlociTable() {
    try {
      awaited(dynamo.describeTable(
          describe -> describe.tableName(FlociProfile.TABLE)));
    } catch (RuntimeException unreachable) {
      fail("Floci is down or has no table " + FlociProfile.TABLE
          + ": run pnpm nx up infra-local and apply infra-local-data",
          unreachable);
    }
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }

  private static String idOf(Answer answer) {
    return JsonPath.from(answer.body()).getString("id");
  }

  private static String newKey() {
    return UUID.randomUUID().toString();
  }

  private static AttributeValue text(String value) {
    return AttributeValue.fromS(value);
  }
}
