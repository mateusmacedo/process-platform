package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.board.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import io.smallrye.mutiny.Uni;

/**
 * A matriz rota por permissão do {@code board} (ADR 0033; guia
 * {@code docs/guides/permissoes-por-rota.md}): cada operação do OpenAPI tem a
 * sua linha, e quem não tem a permissão, mesmo com todas as outras do
 * catálogo, é recusado. Operação nova sem linha quebra o teste.
 */
@QuarkusTest
@TestSecurity(user = "sub-matrix")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-matrix")})
class PermissionMatrixTest {

  static final String WORKSPACE = "w-matrix";
  private static final String W = "/v1/workspaces/{workspaceId}";
  private static final String READ = "boards:read";
  private static final String CREATE = "boards:create";
  private static final String UPDATE = "boards:update";
  private static final String DELETE = "boards:delete";
  private static final String START_EXECUTIONS = "executions:start";
  private static final String COMPLETE_TASKS = "tasks:complete";
  private static final String BOARD = W + "/boards/{boardId}";
  private static final String COLUMN = BOARD + "/columns/{columnId}";
  private static final String CARD = W + "/cards/{cardId}";
  private static final String NAMED = "{\"name\":\"Matriz\"}";
  private static final String COLORED = "{\"name\":\"Matriz\","
      + "\"color\":\"primary\"}";
  private static final String TEXT = "{\"text\":\"Matriz\"}";
  private static final String AUTOMATION = "{\"name\":\"Matriz\",\"enabled\":true,"
      + "\"trigger\":{\"kind\":\"event\",\"type\":\"card.moved\",\"version\":1},"
      + "\"actions\":[{\"type\":\"move_card\",\"subject\":\"EVENT_CARD\","
      + "\"target\":{\"kind\":\"done\"}}]}";
  private static final String SAMPLE = "{\"type\":\"card.moved\",\"version\":1,"
      + "\"card\":{\"id\":\"m-card\",\"column\":\"m-column\"}}";

  // NOTE: o catálogo do access (Permission.java do access-core); a pessoa da
  // matriz recebe todas, menos as que a linha tira.
  static final List<String> CATALOG = List.of("workspace:manage",
      "roles:manage", "members:manage", "boards:read", "boards:create",
      "boards:update", "boards:delete", "processes:read", "processes:create",
      "processes:update", "processes:publish", "executions:read",
      "executions:start", "executions:manage", "executions:migrate",
      "tasks:read", "tasks:assign",
      "tasks:complete");

  static final List<Route> MATRIX = List.of(
      Route.get(W + "/changes").allOf(READ),
      Route.get(W + "/boards").allOf(READ),
      Route.post(W + "/boards").body(NAMED).allOf(CREATE),
      Route.get(BOARD).allOf(READ),
      Route.patch(BOARD).body(NAMED).allOf(UPDATE),
      Route.delete(BOARD).allOf(DELETE),
      Route.get(BOARD + "/archive").allOf(READ),
      Route.get(BOARD + "/bindings").allOf(READ),
      Route.put(BOARD + "/bindings/{bindingKey}")
          .body("{\"triggerColumnId\":\"m-column\","
              + "\"processId\":\"m-process\",\"processVersion\":1}")
          .allOf(UPDATE),
      Route.delete(BOARD + "/bindings/{bindingKey}").allOf(UPDATE),
      Route.post(BOARD + "/card-types").body(COLORED).allOf(UPDATE),
      Route.patch(BOARD + "/card-types/{typeId}").body(NAMED).allOf(UPDATE),
      Route.put(BOARD + "/card-types/{typeId}/fields")
          .body("{\"type\":\"object\",\"properties\":{}}").allOf(UPDATE),
      Route.delete(BOARD + "/card-types/{typeId}").allOf(UPDATE),
      Route.get(BOARD + "/automations").allOf(READ),
      Route.post(BOARD + "/automations").body(AUTOMATION).allOf(UPDATE),
      Route.get(BOARD + "/automations/{automationId}").allOf(READ),
      Route.get(BOARD + "/automations/{automationId}/executions").allOf(READ),
      Route.patch(BOARD + "/automations/{automationId}").body(AUTOMATION)
          .allOf(UPDATE),
      Route.delete(BOARD + "/automations/{automationId}").allOf(UPDATE),
      Route.post(BOARD + "/automations/{automationId}/test-runs")
          .body(SAMPLE).allOf(UPDATE),
      Route.get(W + "/automation-templates").allOf(READ),
      Route.get(BOARD + "/cards").query("columnId", "m-column").allOf(READ),
      Route.post(BOARD + "/cards")
          .body("{\"columnId\":\"m-column\",\"title\":\"Matriz\"}")
          .allOf(UPDATE),
      Route.post(BOARD + "/columns").body(NAMED).allOf(UPDATE),
      Route.patch(COLUMN).body(NAMED).allOf(UPDATE),
      Route.delete(COLUMN).allOf(UPDATE),
      Route.post(COLUMN + "/hide").allOf(UPDATE),
      Route.post(COLUMN + "/show").allOf(UPDATE),
      Route.post(COLUMN + "/lock").allOf(UPDATE),
      Route.post(COLUMN + "/unlock").allOf(UPDATE),
      Route.post(COLUMN + "/moves").body("{\"index\":0}").allOf(UPDATE),
      Route.put(COLUMN + "/wip-limit").body("{\"limit\":1}").allOf(UPDATE),
      Route.delete(COLUMN + "/wip-limit").allOf(UPDATE),
      Route.put(BOARD + "/done-column").body("{\"columnId\":\"m-column\"}")
          .allOf(UPDATE),
      Route.delete(BOARD + "/done-column").allOf(UPDATE),
      Route.post(BOARD + "/labels").body(COLORED).allOf(UPDATE),
      Route.patch(BOARD + "/labels/{labelId}").body(NAMED).allOf(UPDATE),
      Route.delete(BOARD + "/labels/{labelId}").allOf(UPDATE),
      Route.put(BOARD + "/rules/{rule}").allOf(UPDATE),
      Route.delete(BOARD + "/rules/{rule}").allOf(UPDATE),
      Route.get(CARD).allOf(READ),
      Route.patch(CARD).body("{\"title\":\"Matriz\"}").allOf(UPDATE),
      Route.get(CARD + "/activity").allOf(READ),
      Route.post(CARD + "/archive").allOf(UPDATE),
      Route.post(CARD + "/restore").allOf(UPDATE),
      Route.put(CARD + "/assignee").body("{\"personId\":\"m-person\"}")
          .allOf(UPDATE),
      Route.delete(CARD + "/assignee").allOf(UPDATE),
      Route.get(CARD + "/attachments").allOf(READ),
      Route.post(CARD + "/attachments")
          .body("{\"name\":\"nota.txt\",\"content\":\"aGVsbG8=\"}")
          .allOf(UPDATE),
      Route.post(CARD + "/attachments/links")
          .body("{\"name\":\"Site\",\"url\":\"https://example.com\"}")
          .allOf(UPDATE),
      Route.delete(CARD + "/attachments/{attachmentId}").allOf(UPDATE),
      Route.get(CARD + "/attachments/{attachmentId}/content").allOf(READ),
      Route.put(CARD + "/blockers/{blockerId}").allOf(UPDATE),
      Route.delete(CARD + "/blockers/{blockerId}").allOf(UPDATE),
      Route.post(CARD + "/capacity-retries").allOf(UPDATE),
      Route.post(CARD + "/checklist").body(TEXT).allOf(UPDATE),
      Route.delete(CARD + "/checklist/{itemId}").allOf(UPDATE),
      Route.post(CARD + "/checklist/{itemId}/check").allOf(UPDATE),
      Route.post(CARD + "/checklist/{itemId}/uncheck").allOf(UPDATE),
      Route.post(CARD + "/checklist/{itemId}/convert").allOf(UPDATE),
      Route.get(CARD + "/comments").allOf(READ),
      Route.post(CARD + "/comments").body(TEXT).allOf(UPDATE),
      Route.delete(CARD + "/comments/{commentId}").allOf(UPDATE),
      Route.post(CARD + "/copies").allOf(UPDATE),
      Route.post(CARD + "/delegations").body("{\"taskId\":\"m-task\"}")
          .allOf(UPDATE, COMPLETE_TASKS),
      Route.put(CARD + "/due").body("{\"date\":\"2026-12-31\"}")
          .allOf(UPDATE),
      Route.delete(CARD + "/due").allOf(UPDATE),
      Route.post(CARD + "/due/complete").allOf(UPDATE),
      Route.post(CARD + "/due/reopen").allOf(UPDATE),
      Route.put(CARD + "/labels/{labelId}").allOf(UPDATE),
      Route.delete(CARD + "/labels/{labelId}").allOf(UPDATE),
      Route.post(CARD + "/moves").body("{\"columnId\":\"m-column\"}")
          .allOf(UPDATE),
      Route.put(CARD + "/parent").body("{\"parentId\":\"m-parent\"}")
          .allOf(UPDATE),
      Route.delete(CARD + "/parent").allOf(UPDATE),
      Route.get(CARD + "/relations").allOf(READ),
      Route.put(CARD + "/relations/{relatedCardId}").allOf(UPDATE),
      Route.delete(CARD + "/relations/{relatedCardId}").allOf(UPDATE),
      Route.post(CARD + "/runs").body("{\"bindingKey\":\"m-binding\"}")
          .allOf(START_EXECUTIONS),
      Route.put(CARD + "/type").body("{\"typeId\":\"m-type\"}")
          .allOf(UPDATE),
      Route.delete(CARD + "/type").allOf(UPDATE));

  @InjectMock
  @RestClient
  AccessClient access;

  static Stream<String> operations() {
    return MATRIX.stream().map(Route::operation);
  }

  @Test
  void coversEveryOperationOfTheOpenApi() {
    Set<String> documented = documentedOperations();
    Set<String> covered = new TreeSet<>();
    for (Route route : MATRIX) {
      covered.add(route.operation());
    }
    Set<String> withoutRow = new TreeSet<>(documented);
    withoutRow.removeAll(covered);
    Set<String> withoutOperation = new TreeSet<>(covered);
    withoutOperation.removeAll(documented);
    assertAll(
        () -> assertTrue(withoutRow.isEmpty(),
            "operations of the OpenAPI without a row: " + withoutRow),
        () -> assertTrue(withoutOperation.isEmpty(),
            "rows without an operation in the OpenAPI: " + withoutOperation),
        () -> assertEquals(MATRIX.size(), covered.size(),
            "the matrix repeats an operation"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("operations")
  void refusesWhoLacksThePermission(String operation) {
    Route route = routeOf(operation);
    for (Set<String> granted : route.refusedGrants(CATALOG)) {
      grant(granted);
      Response response = route.call();
      assertEquals(route.refusedWith(), response.statusCode(),
          () -> operation + " granted " + granted + " answered "
              + response.asString());
      assertEquals(route.refusalCode(), response.path("error.code"),
          () -> operation + " answered " + response.asString());
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("operations")
  void letsWhoHasThePermissionThrough(String operation) {
    Route route = routeOf(operation);
    for (Set<String> granted : route.allowedGrants(CATALOG)) {
      grant(granted);
      Response response = route.call();
      assertFalse(Route.STOPPED_AT_THE_BARRIER.contains(response.statusCode()),
          () -> operation + " granted " + granted + " answered "
              + response.statusCode() + " " + response.asString());
    }
  }

  private void grant(Set<String> permissions) {
    AccessClient.Me person = new AccessClient.Me("p-matrix",
        List.of(new AccessClient.JoinedWorkspace(WORKSPACE,
            List.copyOf(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(person));
    when(access.member(anyString(), anyString(), anyString()))
        .thenAnswer(call -> Uni.createFrom()
            .item(new AccessClient.Member(call.getArgument(2), "Matriz")));
  }

  private static Route routeOf(String operation) {
    for (Route route : MATRIX) {
      if (route.operation().equals(operation)) {
        return route;
      }
    }
    throw new IllegalArgumentException("no row for " + operation);
  }

  private static Set<String> documentedOperations() {
    Map<String, Map<String, Object>> paths = given()
        .queryParam("format", "json").when().get("/q/openapi").then()
        .statusCode(200).extract().jsonPath().getMap("paths");
    Set<String> operations = new TreeSet<>();
    for (Map.Entry<String, Map<String, Object>> path : paths.entrySet()) {
      for (String method : path.getValue().keySet()) {
        if (Route.HTTP_METHODS.contains(method)) {
          operations.add(
              method.toUpperCase(Locale.ROOT) + " " + path.getKey());
        }
      }
    }
    return operations;
  }

  /**
   * Uma linha da matriz: a operação, as permissões que a liberam, o status de
   * quem não as tem e o pedido mínimo que chega até a barreira. Cada comando
   * leva uma chave de idempotência nova e o {@code If-Match}, que a entrada
   * valida antes da permissão.
   */
  record Route(String method, String path, Map<String, String> query,
      String body, Rule rule, List<String> permissions, int refusedWith,
      String refusalCode) {

    static final Set<String> HTTP_METHODS = Set.of("get", "post", "put",
        "patch", "delete");
    static final Set<Integer> STOPPED_AT_THE_BARRIER = Set.of(401, 403, 500);
    private static final Pattern PARAMETER = Pattern.compile("\\{(\\w+)}");

    enum Rule {
      ALL_OF,
      ANY_OF
    }

    static Route get(String path) {
      return new Route("GET", path, Map.of(), null, Rule.ALL_OF, List.of(),
          403, "forbidden");
    }

    static Route post(String path) {
      return new Route("POST", path, Map.of(), null, Rule.ALL_OF, List.of(),
          403, "forbidden");
    }

    static Route put(String path) {
      return new Route("PUT", path, Map.of(), null, Rule.ALL_OF, List.of(),
          403, "forbidden");
    }

    static Route patch(String path) {
      return new Route("PATCH", path, Map.of(), null, Rule.ALL_OF, List.of(),
          403, "forbidden");
    }

    static Route delete(String path) {
      return new Route("DELETE", path, Map.of(), null, Rule.ALL_OF, List.of(),
          403, "forbidden");
    }

    Route query(String name, String value) {
      return new Route(method, path, Map.of(name, value), body, rule,
          permissions, refusedWith, refusalCode);
    }

    Route body(String json) {
      return new Route(method, path, query, json, rule, permissions,
          refusedWith, refusalCode);
    }

    Route allOf(String... required) {
      return new Route(method, path, query, body, Rule.ALL_OF,
          List.of(required), refusedWith, refusalCode);
    }

    String operation() {
      return method + " " + path;
    }

    /** Quem deve ser recusado: o catálogo sem uma das exigidas, ou sem todas. */
    List<Set<String>> refusedGrants(List<String> catalog) {
      List<Set<String>> refused = new ArrayList<>();
      if (rule == Rule.ANY_OF) {
        refused.add(without(catalog, permissions));
        return refused;
      }
      for (String required : permissions) {
        refused.add(without(catalog, List.of(required)));
      }
      return refused;
    }

    /** Quem deve passar: o catálogo inteiro, ou cada alternativa sozinha. */
    List<Set<String>> allowedGrants(List<String> catalog) {
      List<Set<String>> allowed = new ArrayList<>();
      if (rule == Rule.ALL_OF) {
        allowed.add(new LinkedHashSet<>(catalog));
        return allowed;
      }
      for (String alternative : permissions) {
        Set<String> granted = without(catalog, permissions);
        granted.add(alternative);
        allowed.add(granted);
      }
      return allowed;
    }

    // WHY: os recursos do board declaram @Consumes(JSON) na classe; o comando
    // sem corpo e sem esse Content-Type recebe 415, antes da barreira.
    Response call() {
      RequestSpecification request = given().queryParams(query);
      if (!"GET".equals(method)) {
        request.contentType(ContentType.JSON)
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .header("If-Match", "\"1\"");
      }
      if (body != null) {
        request.body(body);
      }
      return request.when().request(method, resolvedPath());
    }

    @Override
    public String toString() {
      return operation();
    }

    private String resolvedPath() {
      Matcher parameter = PARAMETER.matcher(path);
      StringBuilder resolved = new StringBuilder();
      while (parameter.find()) {
        parameter.appendReplacement(resolved, valueOf(parameter.group(1)));
      }
      parameter.appendTail(resolved);
      return resolved.toString();
    }

    private static String valueOf(String parameter) {
      if ("workspaceId".equals(parameter)) {
        return WORKSPACE;
      }
      if ("rule".equals(parameter)) {
        return "parentWaitsChildren";
      }
      return "m-" + parameter.toLowerCase(Locale.ROOT);
    }

    private static Set<String> without(List<String> catalog,
        List<String> removed) {
      Set<String> granted = new LinkedHashSet<>(catalog);
      granted.removeAll(removed);
      return granted;
    }
  }
}
