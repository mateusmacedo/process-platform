package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.test.junit.QuarkusTest;

/**
 * O contrato publicado descreve as rotas da operação assistida: o BFF, o painel
 * e o e2e conferem as respostas contra este documento.
 */
@QuarkusTest
class OpenApiContractTest {

  private static final String WS = "/v1/workspaces/{workspaceId}";
  private static final String SUGGESTIONS = WS + "/assistance/suggestions";
  private static final String ONE = SUGGESTIONS + "/{suggestionId}";
  private static final String SETTINGS = WS + "/assistance/settings";
  private static final Set<String> METHODS = Set.of("get", "post", "put",
      "patch", "delete");

  @Test
  void documentsExactlyTheRoutesOfTheAssistance() throws IOException {
    Set<String> documented = new TreeSet<>();
    for (Map.Entry<String, JsonNode> path : document().path("paths")
        .properties()) {
      for (Map.Entry<String, JsonNode> operation : path.getValue()
          .properties()) {
        if (METHODS.contains(operation.getKey())
            && path.getKey().startsWith("/v1/")) {
          documented.add(operation.getKey() + " " + path.getKey());
        }
      }
    }
    assertEquals(new TreeSet<>(List.of("post " + SUGGESTIONS,
        "get " + SUGGESTIONS, "get " + ONE, "post " + ONE + "/cancel",
        "post " + ONE + "/stop", "post " + ONE + "/resolution",
        "get " + SETTINGS, "put " + SETTINGS,
        "get " + WS + "/changes",
        "get " + WS + "/assistance/explanations")), documented);
  }

  @Test
  void requiresTheIdempotencyKeyOfEveryWrite() throws IOException {
    JsonNode paths = document().path("paths");
    for (String[] write : new String[][]{{SUGGESTIONS, "post"},
        {ONE + "/cancel", "post"}, {ONE + "/stop", "post"},
        {ONE + "/resolution", "post"},
        {SETTINGS, "put"}}) {
      boolean declared = false;
      for (JsonNode parameter : paths.path(write[0]).path(write[1])
          .path("parameters")) {
        declared |= "Idempotency-Key".equals(parameter.path("name").asText())
            && parameter.path("required").asBoolean();
      }
      assertTrue(declared, write[1] + " " + write[0]);
    }
  }

  @Test
  void declaresTheSchemaOfEverySuccessAndTheEnvelopeOfEveryError()
      throws IOException {
    List<String> missing = new ArrayList<>();
    for (Map.Entry<String, JsonNode> path : document().path("paths")
        .properties()) {
      for (Map.Entry<String, JsonNode> operation : path.getValue()
          .properties()) {
        for (Map.Entry<String, JsonNode> response : operation.getValue()
            .path("responses").properties()) {
          String status = response.getKey();
          if (status.equals("204") || status.equals("401")) {
            continue;
          }
          String reference = response.getValue().path("content")
              .path("application/json").path("schema").toString();
          boolean isError = status.startsWith("4") || status.startsWith("5");
          if (reference.isEmpty()
              || (isError && !reference.contains("/ErrorResponse\""))) {
            missing.add(operation.getKey() + " " + path.getKey() + " "
                + status);
          }
        }
      }
    }
    assertEquals(List.of(), missing);
  }

  @Test
  void declaresTheStatusesTheRoutesAnswer() throws IOException {
    JsonNode paths = document().path("paths");

    assertDeclares(paths, SUGGESTIONS, "post", "202", "400", "403", "404",
        "409", "412", "422", "429", "503");
    assertDeclares(paths, ONE, "get", "200", "400", "403", "404", "409",
        "503");
    assertDeclares(paths, ONE + "/cancel", "post", "200", "400", "404", "503");
    assertDeclares(paths, ONE + "/resolution", "post", "204", "400", "403",
        "404", "409", "503");
    assertDeclares(paths, ONE + "/stop", "post", "200", "400", "404", "503");
    assertDeclares(paths, SETTINGS, "put", "200", "400", "403", "404", "409",
        "412", "428", "503");
  }

  @Test
  void describesThePartsAndTheReviewedProposalByType() throws IOException {
    JsonNode schemas = document().path("components").path("schemas");

    JsonNode response = schemas.path("SuggestionResponse").path("properties");
    assertEquals("#/components/schemas/PartView",
        response.path("parts").path("items").path("$ref").asText());
    assertTrue(response.path("proposal").toString()
        .contains("#/components/schemas/ProposalView"));
    JsonNode proposal = schemas.path("ProposalView").path("properties");
    assertTrue(proposal.has("bypassedApprovals"));
    assertEquals("#/components/schemas/StepChangeView",
        proposal.path("changedSteps").path("items").path("$ref").asText());
    assertEquals(6, schemas.path("PartView").path("properties").path("kind")
        .path("enum").size());
  }

  private static void assertDeclares(JsonNode paths, String path,
      String method, String... statuses) {
    JsonNode responses = paths.path(path).path(method).path("responses");
    for (String status : statuses) {
      assertTrue(responses.has(status),
          method + " " + path + " " + status);
    }
  }

  private static JsonNode document() throws IOException {
    String json = given().queryParam("format", "json").get("/q/openapi")
        .then().statusCode(200).extract().asString();
    return new ObjectMapper().readTree(json);
  }
}
