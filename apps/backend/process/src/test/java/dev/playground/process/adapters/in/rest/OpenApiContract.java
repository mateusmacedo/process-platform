package dev.playground.process.adapters.in.rest;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

/**
 * NOTE: o contrato versionado (OpenAPI 3.1, dialeto 2020-12) conferido contra
 * o corpo de uma resposta, com os esquemas fechados em memória: o objeto que
 * declara {@code properties} e não {@code additionalProperties} recusa o campo
 * que o contrato não lista. Lê o arquivo, e não {@code /q/openapi}, porque o
 * emissor de teste gera outro documento (README do serviço).
 */
final class OpenApiContract {

  private static final String FILE = "openapi/openapi.yaml";
  private static final String JSON = "application/json";
  private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
  private static final ObjectMapper BODY = new ObjectMapper();
  private static final Set<String> HTTP_METHODS = Set.of("get", "put", "post",
      "delete", "patch", "options", "head", "trace");

  private final ObjectNode document;
  private final SchemaRegistry registry = SchemaRegistry
      .withDefaultDialect(SpecificationVersion.DRAFT_2020_12);

  private OpenApiContract(ObjectNode document) {
    this.document = document;
  }

  static OpenApiContract versioned() throws IOException {
    return of(versionedFile());
  }

  /** O arquivo como está, sem fechar nada, para o teste adulterá-lo. */
  static JsonNode versionedFile() throws IOException {
    return YAML.readTree(Path.of(FILE).toFile());
  }

  /** O contrato dado, em cópia, com os esquemas fechados. */
  static OpenApiContract of(JsonNode openApi) {
    ObjectNode copy = openApi.deepCopy();
    for (JsonNode schema : copy.path("components").path("schemas")) {
      close(schema);
    }
    return new OpenApiContract(copy);
  }

  /** As operações do contrato, como {@code POST /v1/...}. */
  Set<String> operations() {
    Set<String> operations = new TreeSet<>();
    for (Map.Entry<String, JsonNode> path : document.path("paths")
        .properties()) {
      for (Map.Entry<String, JsonNode> method : path.getValue()
          .properties()) {
        if (HTTP_METHODS.contains(method.getKey())) {
          operations.add(method.getKey().toUpperCase(Locale.ROOT) + " "
              + path.getKey());
        }
      }
    }
    return operations;
  }

  boolean declares(String operation, int status) {
    return !response(operation, status).isMissingNode();
  }

  boolean declaresBody(String operation, int status) {
    return response(operation, status).path("content").has(JSON);
  }

  /**
   * O que o esquema da resposta recusa no corpo, um texto por erro; vazio
   * quando o corpo passa.
   */
  List<String> refusals(String operation, int status, String body)
      throws IOException {
    JsonNode response = response(operation, status);
    if (response.isMissingNode()) {
      return List.of(operation + " declares no " + status + " response");
    }
    JsonNode declared = response.path("content").path(JSON).path("schema");
    if (declared.isMissingNode()) {
      return List.of(operation + " declares no JSON body for " + status);
    }
    ObjectNode root = declared.deepCopy();
    close(root);
    root.set("components", document.get("components"));
    Schema schema = registry.getSchema(root);
    List<String> refusals = new ArrayList<>();
    for (Error error : schema.validate(BODY.readTree(body))) {
      refusals.add(error.getKeyword() + " at " + pointer(error) + ": "
          + error.getMessage());
    }
    return refusals;
  }

  private JsonNode response(String operation, int status) {
    int space = operation.indexOf(' ');
    String method = operation.substring(0, space).toLowerCase(Locale.ROOT);
    String path = operation.substring(space + 1);
    return document.path("paths").path(path).path(method).path("responses")
        .path(String.valueOf(status));
  }

  private static String pointer(Error error) {
    String pointer = error.getInstanceLocation().toString();
    return pointer.isEmpty() ? "/" : pointer;
  }

  /**
   * WHY: {@code allOf} não se fecha por ramo, porque cada ramo recusaria o
   * campo do outro; o contrato de hoje não o usa, e o dia em que usar pede o
   * {@code unevaluatedProperties}, decidido à mão em vez de um falso positivo.
   */
  private static void close(JsonNode schema) {
    if (!(schema instanceof ObjectNode node)) {
      return;
    }
    if (node.has("allOf")) {
      throw new IllegalStateException(
          "allOf cannot be closed per branch: " + node);
    }
    if (node.has("properties") && !node.has("additionalProperties")) {
      node.put("additionalProperties", false);
    }
    for (JsonNode property : node.path("properties")) {
      close(property);
    }
    close(node.get("items"));
    close(node.get("additionalProperties"));
    for (JsonNode branch : node.path("anyOf")) {
      close(branch);
    }
    for (JsonNode branch : node.path("oneOf")) {
      close(branch);
    }
  }
}
