package dev.processplatform.process.adapters.in.rest;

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

import dev.processplatform.process.adapters.out.rest.AccessClient;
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
 * A matriz rota por permissão do {@code process} (ADR 0033; guia
 * {@code docs/guides/permissoes-por-rota.md}): cada operação do OpenAPI tem a
 * sua linha, e quem não tem a permissão, mesmo com todas as outras do
 * catálogo, é recusado. Operação nova sem linha quebra o teste.
 */
@QuarkusTest
@TestSecurity(user = "sub-matrix")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-matrix")})
class PermissionMatrixTest {

  private static final String WORKSPACE = "w-matrix";
  private static final String W = "/v1/workspaces/{workspaceId}";
  private static final String READ = "processes:read";
  private static final String CREATE = "processes:create";
  private static final String UPDATE = "processes:update";
  private static final String PUBLISH = "processes:publish";
  private static final String MANAGE_WORKSPACE = "workspace:manage";
  private static final String PROCESS = W + "/processes/{processId}";
  private static final String DOCUMENT = "{\"document\":" + Documents.VALID
      + "}";
  private static final String SAMPLE_SET = "{\"name\":\"Matriz\","
      + "\"input\":{},\"answers\":[]}";

  // NOTE: o catálogo do access (Permission.java do access-core); a pessoa da
  // matriz recebe todas, menos as que a linha tira.
  private static final List<String> CATALOG = List.of("workspace:manage",
      "roles:manage", "members:manage", "boards:read", "boards:create",
      "boards:update", "boards:delete", "processes:read", "processes:create",
      "processes:update", "processes:publish", "executions:read",
      "executions:start", "executions:manage", "executions:migrate",
      "tasks:read", "tasks:assign",
      "tasks:complete");

  private static final List<Route> MATRIX = List.of(
      Route.get(W + "/activity-types").allOf(READ),
      Route.get(W + "/connections").anyOf(READ, MANAGE_WORKSPACE),
      Route.post(W + "/connections").body("{}").allOf(MANAGE_WORKSPACE),
      Route.get(W + "/connections/{connectionId}").anyOf(READ,
          MANAGE_WORKSPACE),
      Route.patch(W + "/connections/{connectionId}").body("{}")
          .allOf(MANAGE_WORKSPACE),
      Route.delete(W + "/connections/{connectionId}").allOf(MANAGE_WORKSPACE),
      Route.get(W + "/node-types").allOf(READ),
      Route.get(W + "/partners").anyOf(READ, MANAGE_WORKSPACE),
      Route.post(W + "/partners").body("{}").allOf(MANAGE_WORKSPACE),
      Route.get(W + "/partners/{partnerId}").anyOf(READ, MANAGE_WORKSPACE),
      Route.patch(W + "/partners/{partnerId}").body("{}")
          .allOf(MANAGE_WORKSPACE),
      Route.delete(W + "/partners/{partnerId}").allOf(MANAGE_WORKSPACE),
      Route.get(W + "/processes").allOf(READ),
      Route.post(W + "/processes")
          .body("{\"name\":\"Matriz\",\"document\":" + Documents.VALID
              + "}")
          .allOf(CREATE),
      Route.get(PROCESS).allOf(READ),
      Route.patch(PROCESS).body("{\"name\":\"Matriz\"}").allOf(UPDATE),
      Route.post(PROCESS + "/archive").allOf(UPDATE),
      Route.post(PROCESS + "/restore").allOf(UPDATE),
      Route.post(PROCESS + "/duplicates").allOf(CREATE),
      Route.get(PROCESS + "/comparisons").allOf(READ),
      Route.post(PROCESS + "/contract-readings")
          .body("{\"fileName\":\"pedido.json\",\"content\":\"{}\","
              + "\"kind\":\"json-example\"}")
          .allOf(READ),
      Route.get(PROCESS + "/draft").allOf(READ),
      Route.put(PROCESS + "/draft").body(DOCUMENT).allOf(UPDATE),
      Route.get(PROCESS + "/draft/revisions").allOf(READ),
      Route.get(PROCESS + "/draft/revisions/{number}").allOf(READ),
      Route.post(PROCESS + "/draft/revisions/{number}/restore").allOf(UPDATE),
      Route.get(PROCESS + "/sample-sets").allOf(UPDATE),
      Route.post(PROCESS + "/sample-sets").body(SAMPLE_SET).allOf(UPDATE),
      Route.get(PROCESS + "/sample-sets/{sampleSetId}").allOf(UPDATE),
      Route.put(PROCESS + "/sample-sets/{sampleSetId}").body(SAMPLE_SET)
          .allOf(UPDATE),
      Route.delete(PROCESS + "/sample-sets/{sampleSetId}").allOf(UPDATE),
      Route.post(PROCESS + "/simulations").body(DOCUMENT).allOf(READ),
      Route.post(PROCESS + "/validations").body(DOCUMENT).allOf(READ),
      Route.get(PROCESS + "/versions").allOf(READ),
      Route.post(PROCESS + "/versions").allOf(PUBLISH),
      Route.get(PROCESS + "/versions/{number}").allOf(READ),
      Route.post(PROCESS + "/versions/{number}/deactivation").allOf(PUBLISH),
      Route.post(W + "/schema-conversions")
          .body("{\"schema\":\"{\\\"type\\\":\\\"object\\\"}\"}")
          .allOf(READ));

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
  record Route(String method, String path, String body, Rule rule,
      List<String> permissions, int refusedWith, String refusalCode) {

    static final Set<String> HTTP_METHODS = Set.of("get", "post", "put",
        "patch", "delete");
    static final Set<Integer> STOPPED_AT_THE_BARRIER = Set.of(401, 403, 500);
    private static final Pattern PARAMETER = Pattern.compile("\\{(\\w+)}");

    enum Rule {
      ALL_OF,
      ANY_OF
    }

    static Route get(String path) {
      return new Route("GET", path, null, Rule.ALL_OF, List.of(), 403,
          "forbidden");
    }

    static Route post(String path) {
      return new Route("POST", path, null, Rule.ALL_OF, List.of(), 403,
          "forbidden");
    }

    static Route put(String path) {
      return new Route("PUT", path, null, Rule.ALL_OF, List.of(), 403,
          "forbidden");
    }

    static Route patch(String path) {
      return new Route("PATCH", path, null, Rule.ALL_OF, List.of(), 403,
          "forbidden");
    }

    static Route delete(String path) {
      return new Route("DELETE", path, null, Rule.ALL_OF, List.of(), 403,
          "forbidden");
    }

    Route body(String json) {
      return new Route(method, path, json, rule, permissions, refusedWith,
          refusalCode);
    }

    Route allOf(String... required) {
      return new Route(method, path, body, Rule.ALL_OF, List.of(required),
          refusedWith, refusalCode);
    }

    Route anyOf(String... alternatives) {
      return new Route(method, path, body, Rule.ANY_OF,
          List.of(alternatives), refusedWith, refusalCode);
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

    Response call() {
      RequestSpecification request = given();
      if (!"GET".equals(method)) {
        request.header("Idempotency-Key", UUID.randomUUID().toString())
            .header("If-Match", "\"1\"");
      }
      if (body != null) {
        request.contentType(ContentType.JSON).body(body);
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
      if ("number".equals(parameter)) {
        return "1";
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
