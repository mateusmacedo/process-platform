package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.BeforeEach;

import io.quarkus.test.junit.QuarkusTestProfile;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

/**
 * "Explicar caminho" com os quatro adaptadores HTTP de verdade contra
 * {@link FakeOwners} e um token assinado. O cenário inicial é o caminho feliz,
 * e cada teste troca a resposta que interessa.
 */
abstract class ExplanationOwnersTestBase extends ApiTestBase {

  static final String REQUEST_ID = "req-q1b-7";
  static final String SECRET = "segredoDoDono";
  static final String CARD_PATH = "/board/v1/workspaces/w-1/cards/c-1";
  static final String RUNS_PATH = "/run/v1/workspaces/w-1/cards/c-1/runs";
  static final String RUN_PATH = "/run/v1/workspaces/w-1/runs/r-1";
  static final String TIMELINE_PATH = RUN_PATH + "/timeline";
  static final String TASK_PATH = "/task/v1/workspaces/w-1/tasks/t-1";
  static final String TASKS_PATH = "/task/v1/workspaces/w-1/tasks";
  static final String VERSION_PATH = "/process/v1/workspaces/w-1/processes/p-1/versions/3";
  static final int SLOW_MILLIS = 4000;

  @BeforeEach
  void scriptTheHappyPath() {
    given().post(owners() + "/_reset").then().statusCode(200);
    answers(CARD_PATH, OwnerBodies.CARD);
    answers(RUNS_PATH, OwnerBodies.runList(null, "r-1"));
    answers(RUN_PATH, OwnerBodies.run("null"));
    answers(TIMELINE_PATH,
        OwnerBodies.page(OwnerBodies.decidedEntry(), null));
    answers(TASK_PATH, OwnerBodies.TASK);
    answers(TASKS_PATH, OwnerBodies.page(OwnerBodies.TASK, null));
    answers(VERSION_PATH, OwnerBodies.VERSION);
  }

  static String owners() {
    String board = ConfigProvider.getConfig()
        .getValue("quarkus.rest-client.board.url", String.class);
    return board.substring(0, board.length() - "/board".length());
  }

  static void answers(String path, String body) {
    script(path, "", 200, body, 0);
  }

  static void answersPage(String path, String cursor, String body) {
    script(path, cursor, 200, body, 0);
  }

  static void refuses(String path, int status) {
    script(path, "", status, "{\"error\":{\"code\":\"made_by_the_owner\","
        + "\"message\":\"" + SECRET + "\"}}", 0);
  }

  static void delays(String path, String body) {
    script(path, "", 200, body, SLOW_MILLIS);
  }

  static void assertOneSourceLine(String ending) {
    try (CapturedLines lines = CapturedLines.of("dev.processplatform")) {
      explain().then().statusCode(200);

      assertEquals(1,
          lines.containing("Source query failed " + ending).size(),
          () -> lines.all().toString());
    }
  }

  static void delaysPage(String path, String cursor, String body,
      int delayMillis) {
    script(path, cursor, 200, body, delayMillis);
  }

  private static void script(String path, String cursor, int status,
      String body, int delayMillis) {
    given().contentType(ContentType.JSON)
        .body(Map.of("path", path, "cursor", cursor, "status", status, "body",
            body, "delayMillis", delayMillis))
        .post(owners() + "/_script").then().statusCode(200);
  }

  static String token() {
    return ConfigProvider.getConfig().getValue(SignedAccessToken.VALUE,
        String.class);
  }

  static Response explain() {
    return explanationOf(Map.of("cardId", "c-1"));
  }

  static Response explainTheRun() {
    return explanationOf(Map.of("cardId", "c-1", "runId", "r-1"));
  }

  private static Response explanationOf(Map<String, String> query) {
    return given().header("Authorization", "Bearer " + token())
        .header("X-Request-Id", REQUEST_ID).queryParams(query)
        .get(BASE + "/explanations");
  }

  static List<Map<String, String>> received() {
    return given().get(owners() + "/_requests").jsonPath().getList("$");
  }

  static List<Map<String, String>> receivedAt(String path) {
    return received().stream().filter(call -> call.get("path").equals(path))
        .toList();
  }

  /** Token e id do pedido em cada chamada feita a um dono. */
  static void assertEveryCallCarriesTheCaller() {
    List<Map<String, String>> calls = received();
    assertFalse(calls.isEmpty());
    for (Map<String, String> call : calls) {
      assertEquals("Bearer " + token(), call.get("authorization"),
          call.get("path"));
      assertEquals(REQUEST_ID, call.get("requestId"), call.get("path"));
    }
  }

  /** Nada do dono, nem o endereço dele, na resposta ou no log. */
  static Response explainedWithoutLeaking(Supplier<Response> request) {
    String address = "localhost:" + URI.create(owners()).getPort();
    try (CapturedLines lines = CapturedLines.of("")) {
      Response response = request.get();
      String body = response.asString();
      assertFalse(body.contains(SECRET), body);
      assertFalse(body.contains(address), body);
      assertEquals(List.of(), lines.containing(SECRET));
      assertEquals(List.of(), lines.containing(address));
      return response;
    }
  }

  /**
   * Os adaptadores de verdade no lugar dos dublês. O prazo de leitura do
   * cliente fica maior que o prazo por chamada, para vencer sempre o da
   * chamada.
   */
  public static class RealOwners implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      String owners = FakeOwners.serve();
      Map<String, String> config = new HashMap<>(SignedAccessToken.config());
      for (String owner : List.of("board", "run", "task", "process")) {
        config.put("quarkus.rest-client." + owner + ".url",
            owners + "/" + owner);
        config.put("quarkus.rest-client." + owner + ".read-timeout", "20000");
      }
      config.put("quarkus.arc.exclude-types",
          String.join(",", StubExplainedCards.class.getName(),
              StubExplainedRuns.class.getName(),
              StubExplainedTasks.class.getName(),
              StubExplainedVersions.class.getName(),
              StubCatalog.class.getName()));
      return config;
    }
  }
}
