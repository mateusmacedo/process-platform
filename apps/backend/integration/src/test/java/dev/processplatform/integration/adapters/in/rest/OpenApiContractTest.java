package dev.processplatform.integration.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.test.junit.QuarkusTest;

/**
 * O contrato que o serviço publica descreve o que as rotas respondem: toda
 * resposta com corpo declara o esquema dele, e as que levam a revisão ou o
 * endereço do recurso declaram o cabeçalho. O painel, o BFF e o e2e conferem as
 * respostas contra este documento.
 */
@QuarkusTest
class OpenApiContractTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String WEBHOOKS = "/v1/workspaces/{workspaceId}/webhooks";
  private static final String INBOUND = "/v1/workspaces/{workspaceId}/inbound-integrations";
  private static final String INBOUND_ONE = INBOUND + "/{integrationId}";
  private static final String INBOUND_RECEPTIONS = INBOUND_ONE + "/receptions";
  private static final String WEBHOOK = WEBHOOKS + "/{webhookId}";

  @Test
  void everyResponseWithABodyDeclaresItsSchema() throws IOException {
    List<String> withoutSchema = new ArrayList<>();
    for (Map.Entry<String, JsonNode> path : fields(document().path("paths"))) {
      for (Map.Entry<String, JsonNode> operation : fields(path.getValue())) {
        for (Map.Entry<String, JsonNode> response : fields(
            operation.getValue().path("responses"))) {
          if (hasBody(response.getKey())
              && !declaresSchema(response.getValue())) {
            withoutSchema.add(operation.getKey().toUpperCase() + " "
                + path.getKey() + " " + response.getKey());
          }
        }
      }
    }
    assertTrue(withoutSchema.isEmpty(),
        () -> "responses with a body and no schema: " + withoutSchema);
  }

  @Test
  void theRevisionLeavesInTheEtagHeader() throws IOException {
    JsonNode paths = document().path("paths");
    assertTrue(
        declaresHeader(response(paths, WEBHOOKS, "post", "201"), "ETag"));
    assertTrue(
        declaresHeader(response(paths, WEBHOOK, "patch", "200"), "ETag"));
  }

  @Test
  void theCreatedWebhookAddressLeavesInTheLocationHeader() throws IOException {
    JsonNode paths = document().path("paths");
    assertTrue(
        declaresHeader(response(paths, WEBHOOKS, "post", "201"), "Location"));
  }

  @Test
  void theInboundCreationDeclaresItsEtagAndLocation() throws IOException {
    JsonNode paths = document().path("paths");
    assertTrue(
        declaresHeader(response(paths, INBOUND, "post", "201"), "ETag"));
    assertTrue(
        declaresHeader(response(paths, INBOUND, "post", "201"), "Location"));
  }

  @Test
  void theInboundRoutesDeclareTheirSchemasAndPreconditions()
      throws IOException {
    JsonNode paths = document().path("paths");
    assertTrue(declaresHeader(response(paths, INBOUND_ONE, "patch", "200"),
        "ETag"));
    assertTrue(response(paths, INBOUND, "get", "200").path("content")
        .path("application/json").has("schema"));
    assertTrue(response(paths, INBOUND_RECEPTIONS, "get", "200").path("content")
        .path("application/json").has("schema"));
  }

  @Test
  void theFieldsThatMayBeNullAreDeclaredNullable() throws IOException {
    JsonNode schemas = document().path("components").path("schemas");
    JsonNode delivery = schemas.path("DeliveryResponse").path("properties");
    for (String field : List.of("lastStatusCode", "lastResponseSummary",
        "signature", "nextAttemptAt")) {
      assertTrue(isNullable(delivery.path(field)),
          () -> "DeliveryResponse." + field + " is not nullable");
    }
    JsonNode page = schemas.path("DeliveriesResponse").path("properties");
    assertTrue(isNullable(page.path("nextCursor")));
  }

  @Test
  void theInboundReceptionsDeclareTheirNullableAndRequiredFields()
      throws IOException {
    JsonNode schemas = document().path("components").path("schemas");
    JsonNode page = schemas.path("InboundReceptionsResponse")
        .path("properties");
    assertTrue(isNullable(page.path("nextCursor")));
    JsonNode item = schemas.path("Item");
    for (String field : List.of("reason", "kind", "summary")) {
      assertTrue(isNullable(item.path("properties").path(field)),
          () -> "Item." + field + " is not nullable");
    }
    for (String field : List.of("receivedAt", "senderKey", "outcome")) {
      assertTrue(isRequired(item, field),
          () -> "Item." + field + " is not required");
    }
  }

  /**
   * Toda resposta de erro declarada leva o envelope {@code ErrorResponse}, exceto
   * as que o Quarkus devolve sem corpo (401 do OIDC e 413 do limite de corpo).
   */
  @Test
  void everyDeclaredErrorResponseCarriesTheServiceEnvelope()
      throws IOException {
    JsonNode paths = document().path("paths");
    List<String> bodiless = List.of("401", "413");
    List<String> missing = new ArrayList<>();
    for (Map.Entry<String, JsonNode> path : fields(paths)) {
      for (Map.Entry<String, JsonNode> operation : fields(path.getValue())) {
        for (Map.Entry<String, JsonNode> response : fields(
            operation.getValue().path("responses"))) {
          String status = response.getKey();
          boolean isError = status.startsWith("4") || status.startsWith("5");
          if (!isError || bodiless.contains(status)) {
            continue;
          }
          if (!refersToErrorResponse(response.getValue())) {
            missing
                .add(path.getKey() + " " + operation.getKey() + " " + status);
          }
        }
      }
    }
    assertTrue(missing.isEmpty(),
        () -> "respostas de erro sem o schema ErrorResponse: " + missing);
  }

  private static boolean refersToErrorResponse(JsonNode response) {
    return response.path("content").path("application/json").path("schema")
        .path("$ref").asText("").endsWith("/ErrorResponse");
  }

  private static boolean isRequired(JsonNode schema, String field) {
    for (JsonNode name : schema.path("required")) {
      if (field.equals(name.asText())) {
        return true;
      }
    }
    return false;
  }

  private static JsonNode document() throws IOException {
    String json = given().queryParam("format", "json").get("/q/openapi")
        .then().statusCode(200).extract().asString();
    return JSON.readTree(json);
  }

  private static JsonNode response(JsonNode paths, String path, String method,
      String status) {
    return paths.path(path).path(method).path("responses").path(status);
  }

  private static boolean hasBody(String status) {
    return status.startsWith("2") && !status.equals("204");
  }

  private static boolean declaresSchema(JsonNode response) {
    return response.path("content").path("application/json").has("schema");
  }

  private static boolean declaresHeader(JsonNode response, String name) {
    return response.path("headers").has(name);
  }

  private static boolean isNullable(JsonNode property) {
    boolean flagged = property.path("nullable").asBoolean(false);
    boolean typedWithNull = false;
    for (JsonNode type : property.path("type")) {
      typedWithNull |= "null".equals(type.asText());
    }
    return flagged || typedWithNull;
  }

  private static Iterable<Map.Entry<String, JsonNode>> fields(JsonNode node) {
    Iterator<Map.Entry<String, JsonNode>> iterator = node.properties()
        .iterator();
    return () -> iterator;
  }
}
