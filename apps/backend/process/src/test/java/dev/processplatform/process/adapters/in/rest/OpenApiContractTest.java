package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

/**
 * O que o {@link OpenApiContract} recusa, com o contrato versionado
 * adulterado em memória, e a garantia de que o
 * {@link OpenApiResponsesTest} cobre toda operação do contrato.
 */
class OpenApiContractTest {

  private static final String PROCESS = "GET /v1/workspaces/{workspaceId}/processes/{processId}";
  private static final String VERSION = "GET /v1/workspaces/{workspaceId}/processes/{processId}/versions/{number}";
  private static final String SIMULATION = "POST /v1/workspaces/{workspaceId}/processes/{processId}/simulations";
  private static final String REMOVAL = "DELETE /v1/workspaces/{workspaceId}/connections/{connectionId}";

  private static final String SUMMARY = """
      {"id":"p-1","name":"Admissão","description":null,"archived":false,\
      "draftRevision":{"id":"r-1","number":1},"lastVersion":null,\
      "updatedAt":"2026-12-22T00:00:00Z","revision":1}""";

  private static final String FREE_FORM_VERSION = """
      {"number":1,"hash":"h-1","sourceRevision":"r-1","author":"p-ana",\
      "at":"2026-12-22T00:00:00Z","active":true,"semantics":3,\
      "processName":"Admissão","document":{"any":{"shape":[1,"a",null]}},\
      "operations":[]}""";

  private static final String SIMULATION_WITH_EFFECT = """
      {"status":"running","finished":false,"outcome":null,"applied":0,\
      "trail":[%s],"open":[],"states":{},"takenExits":[],"data":{},\
      "progress":{},"issues":[],"correlations":[]}""";

  private static ObjectNode versionedFile() throws IOException {
    return (ObjectNode) OpenApiContract.versionedFile();
  }

  private static ObjectNode propertiesOf(ObjectNode contract, String schema) {
    return (ObjectNode) contract.path("components").path("schemas")
        .path(schema).path("properties");
  }

  @Test
  void acceptsTheBodyThatTheVersionedContractDescribes() throws IOException {
    assertEquals(List.of(),
        OpenApiContract.versioned().refusals(PROCESS, 200, SUMMARY));
  }

  @Test
  void refusesAFieldTheResponseHasAndTheContractDoesNotList()
      throws IOException {
    ObjectNode file = versionedFile();
    propertiesOf(file, "ProcessSummaryResponse").remove("revision");

    List<String> refusals = OpenApiContract.of(file).refusals(PROCESS, 200,
        SUMMARY);

    assertEquals(1, refusals.size(), refusals::toString);
    assertTrue(refusals.get(0).startsWith("additionalProperties at /"),
        refusals::toString);
  }

  @Test
  void refusesAFieldThatTheContractRenamed() throws IOException {
    ObjectNode file = versionedFile();
    ObjectNode properties = propertiesOf(file, "ProcessSummaryResponse");
    properties.set("title", properties.remove("name"));

    List<String> refusals = OpenApiContract.of(file).refusals(PROCESS, 200,
        SUMMARY);

    assertEquals(2, refusals.size(), refusals::toString);
    assertTrue(refusals.stream()
        .anyMatch(refusal -> refusal.startsWith("additionalProperties at /")),
        refusals::toString);
    assertTrue(refusals.stream().anyMatch(
        refusal -> refusal.startsWith("required at /")
            && refusal.contains("title")),
        refusals::toString);
  }

  @Test
  void refusesAFieldWhoseTypeTheContractChanged() throws IOException {
    ObjectNode file = versionedFile();
    ((ObjectNode) propertiesOf(file, "ProcessSummaryResponse")
        .get("archived")).put("type", "string");

    List<String> refusals = OpenApiContract.of(file).refusals(PROCESS, 200,
        SUMMARY);

    assertEquals(1, refusals.size(), refusals::toString);
    assertTrue(refusals.get(0).startsWith("type at /archived"),
        refusals::toString);
  }

  @Test
  void refusesAResponseThatLeavesOutADeclaredField() throws IOException {
    String withoutName = SUMMARY.replace("\"name\":\"Admissão\",", "");

    List<String> refusals = OpenApiContract.versioned().refusals(PROCESS, 200,
        withoutName);

    assertEquals(1, refusals.size(), refusals::toString);
    assertTrue(refusals.get(0).startsWith("required at /"),
        refusals::toString);
    assertTrue(refusals.get(0).contains("name"), refusals::toString);
  }

  @Test
  void refusesAnEmptyResponse() throws IOException {
    assertFalse(OpenApiContract.versioned().refusals(PROCESS, 200, "{}")
        .isEmpty());
  }

  @Test
  void acceptsAFieldTheServiceLeavesOutWhenItIsNull() throws IOException {
    String withoutFields = """
        {"error":{"code":"not_found","message":"Processo não encontrado",\
        "requestId":"r-1"}}""";

    assertEquals(List.of(), OpenApiContract.versioned().refusals(PROCESS, 404,
        withoutFields));
  }

  @Test
  void namesOnlyOmittedPropertiesThatTheContractStillDeclares()
      throws IOException {
    JsonNode schemas = OpenApiContract.versionedFile().path("components")
        .path("schemas");

    for (Map.Entry<String, Set<String>> omitted : OpenApiContract
        .omittedWhenNull().entrySet()) {
      JsonNode properties = schemas.path(omitted.getKey()).path("properties");
      for (String property : omitted.getValue()) {
        assertTrue(properties.has(property),
            () -> omitted.getKey() + "." + property
                + " is not in the contract anymore");
      }
    }
  }

  @Test
  void keepsAFreeFormObjectOpen() throws IOException {
    assertEquals(List.of(), OpenApiContract.versioned().refusals(VERSION, 200,
        FREE_FORM_VERSION));
  }

  @Test
  void closesEachBranchOfAOneOf() throws IOException {
    OpenApiContract contract = OpenApiContract.versioned();

    assertEquals(List.of(), contract.refusals(SIMULATION, 200,
        SIMULATION_WITH_EFFECT.formatted("{\"type\":\"process-started\"}")));
    assertFalse(contract.refusals(SIMULATION, 200,
        SIMULATION_WITH_EFFECT.formatted(
            "{\"type\":\"process-started\",\"extra\":1}"))
        .isEmpty());
  }

  @Test
  void reportsAStatusThatTheContractDoesNotDeclare() throws IOException {
    OpenApiContract contract = OpenApiContract.versioned();

    assertFalse(contract.declares(PROCESS, 418));
    assertEquals(List.of(PROCESS + " declares no 418 response"),
        contract.refusals(PROCESS, 418, "{}"));
  }

  @Test
  void tellsAResponseWithoutABodyFromOneWithABody() throws IOException {
    OpenApiContract contract = OpenApiContract.versioned();

    assertTrue(contract.declares(REMOVAL, 204));
    assertFalse(contract.declaresBody(REMOVAL, 204));
    assertTrue(contract.declaresBody(PROCESS, 200));
  }

  @Test
  void stopsAtAnAllOfInsteadOfFlaggingEveryBranch() throws IOException {
    JsonNode withAllOf = new ObjectMapper(new YAMLFactory()).readTree("""
        components:
          schemas:
            Both:
              allOf:
              - type: object
        """);

    assertThrows(IllegalStateException.class,
        () -> OpenApiContract.of(withAllOf));
  }

  @Test
  void coversEveryOperationOfTheContract() throws IOException {
    Set<String> covered = new HashSet<>();
    for (Method method : OpenApiResponsesTest.class.getDeclaredMethods()) {
      OpenApiResponsesTest.Covers covers = method
          .getAnnotation(OpenApiResponsesTest.Covers.class);
      if (covers != null) {
        covered.add(covers.value());
      }
    }
    Set<String> operations = OpenApiContract.versioned().operations();
    Set<String> missing = new HashSet<>(operations);
    missing.removeAll(covered);
    Set<String> unknown = new HashSet<>(covered);
    unknown.removeAll(operations);

    assertTrue(missing.isEmpty(),
        () -> "operations of the contract without a response test: "
            + missing);
    assertTrue(unknown.isEmpty(),
        () -> "response tests for operations the contract does not declare: "
            + unknown);
  }
}
