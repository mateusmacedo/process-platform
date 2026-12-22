package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

/**
 * Paridade entre o contrato versionado e os eventos {@code httpApi} do
 * {@code serverless.yml}: toda operação do OpenAPI tem uma rota no API Gateway,
 * e toda rota tem uma operação no contrato.
 */
class GatewayRoutesParityTest {

  // WHY: o Test do Gradle roda no diretório do projeto, então os caminhos são
  // relativos a apps/backend/board.
  private static final String OPENAPI_FILE = "openapi/openapi.yaml";
  private static final String SERVERLESS_FILE = "serverless.yml";

  // WHY: /health é a checagem de saúde do serviço, fora do contrato do domínio,
  // e por isso não está no OpenAPI.
  private static final Set<String> ROUTES_WITHOUT_OPERATION = Set
      .of("GET /health");

  private static final Set<String> HTTP_METHODS = Set.of("get", "put", "post",
      "delete", "options", "head", "patch", "trace");
  private static final Comparator<Route> BY_TEXT = Comparator
      .comparing(Route::toString);
  private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

  @Test
  void everyOpenApiOperationHasAGatewayRoute() throws IOException {
    Set<Route> operations = openApiOperations(read(OPENAPI_FILE));
    Set<Route> routes = gatewayRoutes(read(SERVERLESS_FILE));
    assertFalse(operations.isEmpty(), "no operation parsed from the OpenAPI");
    assertFalse(routes.isEmpty(),
        "no httpApi event parsed from serverless.yml");
    List<Route> missing = unmatched(operations, routes);
    assertTrue(missing.isEmpty(),
        () -> "operations without an httpApi event in serverless.yml: "
            + missing);
  }

  @Test
  void everyGatewayRouteHasAnOperationOrIsAnException() throws IOException {
    Set<Route> operations = openApiOperations(read(OPENAPI_FILE));
    Set<Route> routes = gatewayRoutes(read(SERVERLESS_FILE));
    List<Route> unexplained = unexplainedRoutes(routes, operations);
    assertTrue(unexplained.isEmpty(),
        () -> "httpApi events without an operation in the OpenAPI: "
            + unexplained);
  }

  @Test
  void exceptionsAreStillNeeded() throws IOException {
    Set<String> operations = templatesOf(openApiOperations(read(OPENAPI_FILE)));
    Set<String> routes = templatesOf(gatewayRoutes(read(SERVERLESS_FILE)));
    for (String exception : ROUTES_WITHOUT_OPERATION) {
      assertTrue(routes.contains(exception),
          () -> exception + " is an exception but has no httpApi event");
      assertFalse(operations.contains(exception),
          () -> exception + " is an exception but the OpenAPI declares it");
    }
  }

  @Test
  void reportsAnOperationWhoseGatewayRouteWasRemoved() throws IOException {
    Route automations = new Route("POST",
        "/v1/workspaces/{workspaceId}/boards/{boardId}/automations");
    JsonNode serverless = read(SERVERLESS_FILE);
    removeHttpApiEvent(serverless, automations);
    List<Route> missing = unmatched(openApiOperations(read(OPENAPI_FILE)),
        gatewayRoutes(serverless));
    assertEquals(List.of(automations), missing);
  }

  @Test
  void reportsAGatewayRouteWithoutOperation() throws IOException {
    Route probe = new Route("GET", "/v1/parity-probe");
    JsonNode serverless = read(SERVERLESS_FILE);
    addHttpApiEvent(serverless, probe);
    List<Route> unexplained = unexplainedRoutes(
        gatewayRoutes(serverless), openApiOperations(read(OPENAPI_FILE)));
    assertEquals(List.of(probe), unexplained);
  }

  private static JsonNode read(String file) throws IOException {
    return YAML.readTree(Path.of(file).toFile());
  }

  private static Set<Route> openApiOperations(JsonNode openApi) {
    Set<Route> operations = new TreeSet<>(BY_TEXT);
    for (Map.Entry<String, JsonNode> path : openApi.path("paths")
        .properties()) {
      Iterator<String> names = path.getValue().fieldNames();
      while (names.hasNext()) {
        String name = names.next();
        if (HTTP_METHODS.contains(name)) {
          operations
              .add(new Route(name.toUpperCase(Locale.ROOT), path.getKey()));
        }
      }
    }
    return operations;
  }

  private static Set<Route> gatewayRoutes(JsonNode serverless) {
    Set<Route> routes = new TreeSet<>(BY_TEXT);
    for (JsonNode function : serverless.path("functions")) {
      for (JsonNode event : function.path("events")) {
        if (event.has("httpApi")) {
          routes.add(httpApiRoute(event.get("httpApi")));
        }
      }
    }
    return routes;
  }

  // NOTE: forma abreviada (httpApi: 'GET /x' ou '*') falha aqui, em vez de sair
  // do teste em silêncio.
  private static Route httpApiRoute(JsonNode httpApi) {
    if (!httpApi.isObject()) {
      throw new AssertionError(
          "httpApi must be a mapping with method and path, got: " + httpApi);
    }
    return new Route(requiredText(httpApi, "method").toUpperCase(Locale.ROOT),
        requiredText(httpApi, "path"));
  }

  private static String requiredText(JsonNode httpApi, String field) {
    JsonNode value = httpApi.get(field);
    if (value == null || !value.isTextual()) {
      throw new AssertionError(
          "httpApi without a text " + field + ": " + httpApi);
    }
    return value.asText();
  }

  private static void removeHttpApiEvent(JsonNode serverless, Route route) {
    ArrayNode events = handlerEvents(serverless);
    for (int index = 0; index < events.size(); index++) {
      JsonNode event = events.get(index);
      if (event.has("httpApi")
          && httpApiRoute(event.get("httpApi")).equals(route)) {
        events.remove(index);
        return;
      }
    }
    throw new AssertionError(
        "no httpApi event for " + route + " in serverless.yml");
  }

  private static void addHttpApiEvent(JsonNode serverless, Route route) {
    handlerEvents(serverless).addObject()
        .putObject("httpApi")
        .put("method", route.method().toLowerCase(Locale.ROOT))
        .put("path", route.path());
  }

  private static ArrayNode handlerEvents(JsonNode serverless) {
    JsonNode events = serverless.path("functions").path("handler")
        .path("events");
    if (!events.isArray()) {
      throw new AssertionError(
          "functions.handler.events is not a list in serverless.yml");
    }
    return (ArrayNode) events;
  }

  private static Set<String> templatesOf(Set<Route> routes) {
    Set<String> templates = new HashSet<>();
    for (Route route : routes) {
      templates.add(route.template());
    }
    return templates;
  }

  // WHY: o API Gateway roteia pelo molde do caminho, e não pelo nome do
  // parâmetro; por isso a comparação ignora o nome e a mensagem mostra o
  // original.
  private static List<Route> unmatched(Set<Route> routes, Set<Route> others) {
    Set<String> templates = templatesOf(others);
    List<Route> missing = new ArrayList<>();
    for (Route route : routes) {
      if (!templates.contains(route.template())) {
        missing.add(route);
      }
    }
    return missing;
  }

  private static List<Route> unexplainedRoutes(Set<Route> routes,
      Set<Route> operations) {
    List<Route> unexplained = new ArrayList<>();
    for (Route route : unmatched(routes, operations)) {
      if (!ROUTES_WITHOUT_OPERATION.contains(route.template())) {
        unexplained.add(route);
      }
    }
    return unexplained;
  }

  private record Route(String method, String path) {

    String template() {
      return method + " " + path.replaceAll("\\{[^}]+?(\\+?)\\}", "{$1}");
    }

    @Override
    public String toString() {
      return method + " " + path;
    }
  }
}
