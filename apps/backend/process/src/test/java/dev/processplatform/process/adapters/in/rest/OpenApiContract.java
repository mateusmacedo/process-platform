package dev.processplatform.process.adapters.in.rest;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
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
 * que o contrato não lista e exige o campo que ele declara sem {@code null} no
 * tipo, porque o gerador não escreve {@code required} nas respostas. Lê o
 * arquivo, e não {@code /q/openapi}, porque o emissor de teste gera outro
 * documento (README do serviço).
 */
final class OpenApiContract {

  private static final String FILE = "openapi/openapi.yaml";
  private static final String JSON = "application/json";
  private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
  private static final ObjectMapper BODY = new ObjectMapper();
  private static final Set<String> HTTP_METHODS = Set.of("get", "put", "post",
      "delete", "patch", "options", "head", "trace");

  /**
   * NOTE: as propriedades que o serviço omite quando nulas
   * ({@code @JsonInclude(NON_NULL)}), por esquema do contrato: o contrato as
   * declara sem {@code null} no tipo, então ficam fora do {@code required} em
   * memória. O nome do esquema é o que o gerador deu ao registro, e
   * {@code Field2} é o campo a preencher do passo aberto da simulação; o
   * {@code OpenApiContractTest} falha se um nome daqui deixar de existir.
   */
  private static final Map<String, Set<String>> OMITTED_WHEN_NULL = Map.of(
      "IssueResponse",
      Set.of("nodeId", "edgeId", "laneId", "itemId", "field"),
      "RevisionResponse", Set.of("hash", "restoredFrom"),
      "RevisionsResponse", Set.of("nextCursor"),
      "SampleSetContentResponse", Set.of("start"),
      "LaneEntry", Set.of("previousName"),
      "Field2", Set.of("key", "options", "itemType", "visibleWhen"),
      "Detail", Set.of("fields"),
      "PartnerResponse", Set.of("usedBy"), "ProcessStarted",
      Set.of("step", "name", "trigger", "eventName"));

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
    for (Map.Entry<String, JsonNode> schema : copy.path("components")
        .path("schemas").properties()) {
      close(schema.getValue(),
          OMITTED_WHEN_NULL.getOrDefault(schema.getKey(), Set.of()));
    }
    return new OpenApiContract(copy);
  }

  /** Os esquemas e as propriedades que o serviço omite quando nulas. */
  static Map<String, Set<String>> omittedWhenNull() {
    return OMITTED_WHEN_NULL;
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
    close(root, Set.of());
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
  private static void close(JsonNode schema, Set<String> omittedWhenNull) {
    if (!(schema instanceof ObjectNode node)) {
      return;
    }
    if (node.has("allOf")) {
      throw new IllegalStateException(
          "allOf cannot be closed per branch: " + node);
    }
    if (node.has("properties") && !node.has("additionalProperties")) {
      node.put("additionalProperties", false);
      require(node, omittedWhenNull);
    }
    for (JsonNode property : node.path("properties")) {
      close(property, Set.of());
    }
    close(node.get("items"), Set.of());
    close(node.get("additionalProperties"), Set.of());
    for (JsonNode branch : node.path("anyOf")) {
      close(branch, Set.of());
    }
    for (JsonNode branch : node.path("oneOf")) {
      close(branch, Set.of());
    }
  }

  private static void require(ObjectNode node, Set<String> omittedWhenNull) {
    Set<String> required = new LinkedHashSet<>();
    for (JsonNode declared : node.path("required")) {
      required.add(declared.asText());
    }
    for (Map.Entry<String, JsonNode> property : node.path("properties")
        .properties()) {
      if (!omittedWhenNull.contains(property.getKey())
          && !allowsNull(property.getValue())
          && !property.getValue().path("writeOnly").asBoolean(false)) {
        required.add(property.getKey());
      }
    }
    if (!required.isEmpty()) {
      ArrayNode names = node.putArray("required");
      required.forEach(names::add);
    }
  }

  private static boolean allowsNull(JsonNode schema) {
    JsonNode type = schema.path("type");
    if (type.isTextual() && "null".equals(type.asText())) {
      return true;
    }
    for (JsonNode candidate : type) {
      if ("null".equals(candidate.asText())) {
        return true;
      }
    }
    for (JsonNode branch : schema.path("anyOf")) {
      if (allowsNull(branch)) {
        return true;
      }
    }
    for (JsonNode branch : schema.path("oneOf")) {
      if (allowsNull(branch)) {
        return true;
      }
    }
    return false;
  }
}
