package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.adapters.out.contract.ContractFiles;
import dev.processplatform.process.core.domain.model.ContractFile;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ContractReadingsResourceTest extends ResourceTestBase {

  private static final String CONTRACT = "contract";
  private static final String JSON_EXAMPLE = "json-example";
  private static final String END_OF_CAPTURE = "fim da captura";

  /** Membros de tipo errado, que o leitor de OpenAPI citaria no log. */
  private static final String BROKEN_SWAGGER = """
      swagger: "2.0"
      info: s3gr3d0
      s3gr3d0: 1
      paths: {/x: {get: {responses: {'200': {description: ok, headers:
        {s3gr3d0: null}}}}}}
      """;
  private static final String WRONG_TYPE = """
      {"openapi": "3.0.3", "info": {"title": ["s3gr3d0"]}, "paths": {"/x":
        {"get": {"summary": {"a": "s3gr3d0"}, "deprecated": "s3gr3d0",
          "parameters": [{"name": "f", "in": "query",
            "required": "s3gr3d0", "explode": "s3gr3d0",
            "schema": {"type": "string"}}]}}}}
      """;

  private static String readings(String processId) {
    return PROCESSES + "/" + processId + "/contract-readings";
  }

  private static Map<String, Object> request(String kind, String content,
      List<String> operations) {
    return Map.of("fileName", "estoque.yaml", "content", content, "kind", kind,
        "operations", operations);
  }

  static Response read(String processId, String kind, String content,
      List<String> operations) {
    return given().contentType(ContentType.JSON)
        .body(request(kind, content, operations)).post(readings(processId));
  }

  private static List<String> operationsOf(String processId, String content) {
    return read(processId, CONTRACT, content, List.of()).then()
        .statusCode(200).extract().path("operations.sourceKey");
  }

  static Stream<Arguments> files() {
    return Stream.of(Arguments.of(CONTRACT, ContractFiles.YAML_30),
        Arguments.of(CONTRACT, ContractFiles.JSON_31),
        Arguments.of(CONTRACT, ContractFiles.SWAGGER_STOCK),
        Arguments.of(CONTRACT, ContractFiles.POSTMAN_21),
        Arguments.of(CONTRACT, ContractFiles.wsdl()),
        Arguments.of(JSON_EXAMPLE, ContractFiles.JSON_EXAMPLE));
  }

  @Test
  void listsTheOperationsOfTheContract() {
    read(createdId("Pedidos"), CONTRACT, ContractFiles.YAML_30, List.of())
        .then().statusCode(200)
        .body("source",
            equalTo(Map.of("format", "openapi", "title", "Estoque",
                "version", "1.4")))
        .body("operations.sourceKey", contains(ContractFiles.RESERVE))
        .body("operations[0].name", equalTo("Reservar produto"))
        .body("operations[0].transport", equalTo("http"))
        .body("operations[0].refusal", nullValue())
        .body("declarations", nullValue());
  }

  @Test
  void listsTheContractWhenTheRequestHasNoOperations() {
    given().contentType(ContentType.JSON)
        .body(Map.of("fileName", "estoque.yaml", "content",
            ContractFiles.YAML_30, "kind", CONTRACT))
        .post(readings(createdId("Pedidos"))).then().statusCode(200)
        .body("operations", hasSize(1));
  }

  @Test
  void proposesTheChosenOperationInTheFormatOfTheDocument() {
    read(createdId("Pedidos"), CONTRACT, ContractFiles.YAML_30,
        List.of(ContractFiles.RESERVE)).then().statusCode(200)
        .body("operations", empty())
        .body("declarations.interfaces", hasSize(1))
        .body("declarations.endPoints", hasSize(1))
        .body("declarations.serviceContracts", hasSize(1))
        .body("declarations.messages", hasSize(2))
        .body("declarations.errors", hasSize(1))
        .body("notices.code", hasItem("auth-on-connection"));
  }

  @Test
  void proposesOnlyTheMessageOfAnExample() {
    read(createdId("Pedidos"), JSON_EXAMPLE, ContractFiles.JSON_EXAMPLE,
        List.of()).then().statusCode(200)
        .body("source.format", equalTo(JSON_EXAMPLE))
        .body("source.version", nullValue())
        .body("operations", empty())
        .body("declarations.messages", hasSize(1))
        .body("notices.code", hasItem("value-dropped"));
  }

  /** O documento que o painel grava depois de aceitar a proposta. */
  private static JsonNode declaring(JsonNode declarations) {
    ObjectNode document = ProcessDocuments.toJson(Documents.VALID)
        .deepCopy();
    document.set("declarations", declarations);
    return document;
  }

  @ParameterizedTest
  @MethodSource("files")
  void answersAProposalThatTheValidationAndTheDraftAccept(String kind,
      String content) {
    String id = createdId("Pedidos");
    List<String> chosen = JSON_EXAMPLE.equals(kind)
        ? List.of()
        : operationsOf(id, content);
    String proposed = read(id, kind, content, chosen).then().statusCode(200)
        .extract().asString();
    Map<String, JsonNode> body = Map.of("document",
        declaring(ProcessDocuments.toJson(proposed).get("declarations")));

    given().contentType(ContentType.JSON).body(body)
        .post(PROCESSES + "/" + id + "/validations").then().statusCode(200)
        .body("issues.severity", everyItem(not(equalTo("error"))));
    given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + draftRevisionOf(id) + "\"").body(body)
        .put(PROCESSES + "/" + id + "/draft").then().statusCode(200);
  }

  @Test
  void savesNothing() {
    String id = createdId("Pedidos");

    read(id, CONTRACT, ContractFiles.YAML_30, List.of(ContractFiles.RESERVE))
        .then().statusCode(200);

    given().get(PROCESSES + "/" + id + "/draft").then().statusCode(200)
        .body("revision.number", equalTo(1));
  }

  static Stream<Arguments> refusals() {
    return Stream.of(
        Arguments.of("nome: Estoque", 400, "contract_format_unknown"),
        Arguments.of("swagger: '1.2'", 400, "contract_format_not_supported"),
        Arguments.of(ContractFiles.WSDL_1, 400,
            "contract_without_operations"),
        Arguments.of(ContractFiles.WSDL_2, 400,
            "contract_format_not_supported"),
        Arguments.of("openapi: [", 400, "contract_not_readable"),
        Arguments.of("{\"openapi\": \"3.0.3\", \"paths\": {}}", 400,
            "contract_without_operations"),
        Arguments.of(withOperations(1001), 400,
            "contract_too_many_operations"),
        Arguments.of("a".repeat(ContractFile.MAX_BYTES + 1), 413,
            "contract_too_large"));
  }

  private static String withOperations(int count) {
    StringBuilder paths = new StringBuilder("openapi: 3.0.3\npaths:\n");
    for (int index = 0; index < count; index++) {
      paths.append("  /p").append(index).append(": {get: {}}\n");
    }
    return paths.toString();
  }

  @ParameterizedTest(name = "{2}")
  @MethodSource("refusals")
  void refusesTheFileWithTheCodeOfTheReason(String content, int status,
      String code) {
    read(createdId("Pedidos"), CONTRACT, content, List.of()).then()
        .statusCode(status).body("error.code", equalTo(code));
  }

  @Test
  void refusesTheOperationThatTheFileDoesNotHave() {
    read(createdId("Pedidos"), CONTRACT, ContractFiles.YAML_30,
        List.of("GET /outra")).then().statusCode(400)
        .body("error.code", equalTo("contract_selection_invalid"));
  }

  @Test
  void refusesMoreOperationsThanTheLimitOfAnImport() {
    List<String> chosen = IntStream.range(0, 51)
        .mapToObj(index -> "GET /p" + index).toList();

    read(createdId("Pedidos"), CONTRACT, withOperations(51), chosen).then()
        .statusCode(400)
        .body("error.code", equalTo("contract_selection_invalid"))
        .body("error.message", containsString("50"));
  }

  @Test
  void refusesTheRequestThatDoesNotSayWhatToRead() {
    String id = createdId("Pedidos");

    read(id, "wsdl", ContractFiles.WSDL_1, List.of()).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    read(id, CONTRACT, " ", List.of()).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    read(id, CONTRACT, ContractFiles.YAML_30, List.of(" ")).then()
        .statusCode(400).body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAPersonWithoutThePermissionToRead() {
    String id = createdId("Pedidos");
    grant(List.of("workspace:manage"));

    read(id, CONTRACT, ContractFiles.YAML_30, List.of()).then()
        .statusCode(403).body("error.code", equalTo("forbidden"));
  }

  @Test
  void answersNotFoundForAMissingProcess() {
    read("p-9", CONTRACT, ContractFiles.YAML_30, List.of()).then()
        .statusCode(404).body("error.code", equalTo("not_found"));
  }

  /** As linhas que o recurso escreve enquanto a ação roda. */
  private static List<ExtLogRecord> linesDuring(Runnable action) {
    List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
    ExtHandler handler = new ExtHandler() {

      @Override
      protected void doPublish(ExtLogRecord line) {
        line.copyMdc();
        lines.add(line);
      }
    };
    Logger logger = Logger.getLogger(ContractReadingsResource.class.getName());
    logger.addHandler(handler);
    try {
      action.run();
    } finally {
      logger.removeHandler(handler);
    }
    return lines;
  }

  @Test
  void logsTheProposalInCountsWithTheRequest() {
    String id = createdId("Pedidos");

    List<ExtLogRecord> lines = linesDuring(() -> given()
        .contentType(ContentType.JSON).header("X-Request-Id", "req-7")
        .body(request(CONTRACT, ContractFiles.YAML_30,
            List.of(ContractFiles.RESERVE)))
        .post(readings(id)).then().statusCode(200));

    assertEquals(1, lines.size());
    ExtLogRecord line = lines.getFirst();
    assertEquals("INFO", line.getLevel().getName());
    assertEquals("req-7", line.getMdc("requestId"));
    assertTrue(
        line.getFormattedMessage()
            .matches("Contrato de serviço lido: workspaceId=w-1 processId=" + id
                + " format=openapi operations=1 chosen=1 notices=[1-9]\\d*"
                + " externalReferences=0"),
        line::getFormattedMessage);
  }

  @Test
  void logsTheFormatOfTheWsdlAndTheFilesItCites() {
    String id = createdId("Pedidos");
    String citing = ContractFiles.wsdl().replaceFirst("<wsdl:types>",
        "<wsdl:import namespace=\"urn:x\" location=\"http://interno/x.wsdl\"/>"
            + "<wsdl:types>");

    List<ExtLogRecord> lines = linesDuring(
        () -> read(id, CONTRACT, citing, operationsOf(id, citing)).then()
            .statusCode(200));

    String line = lines.getFirst().getFormattedMessage();
    assertTrue(line.contains(" format=wsdl operations=1 chosen=1 "), line);
    assertTrue(line.endsWith(" externalReferences=1"), line);
  }

  @Test
  void logsTheFormatOfTheSwaggerAndTheFilesItCites() {
    String id = createdId("Pedidos");
    String citing = ContractFiles.SWAGGER_STOCK
        + "x-origem: {$ref: 'http://interno/x.json'}\n";

    List<ExtLogRecord> lines = linesDuring(
        () -> read(id, CONTRACT, citing, List.of(ContractFiles.RESERVE)).then()
            .statusCode(200));

    String line = lines.getFirst().getFormattedMessage();
    assertTrue(line.contains(" format=swagger operations=1 chosen=1 "), line);
    assertTrue(line.endsWith(" externalReferences=1"), line);
  }

  @Test
  void leavesTheListingAndTheRefusalToTheLineOfTheRequest() {
    String id = createdId("Pedidos");

    List<ExtLogRecord> lines = linesDuring(() -> {
      operationsOf(id, ContractFiles.YAML_30);
      read(id, CONTRACT, ContractFiles.WSDL_1, List.of()).then()
          .statusCode(400);
    });

    assertEquals(List.of(), lines);
  }

  @Test
  void repeatsNoSecretOfTheFileInTheAnswerNorInTheLog() {
    String id = createdId("Pedidos");
    StringBuilder answers = new StringBuilder();
    CapturedLog log = CapturedLog.start();
    try {
      files().map(Arguments::get).forEach(file -> answers.append(
          read(id, (String) file[0], (String) file[1], List.of())
              .asString()));
      for (String content : List.of(ContractFiles.YAML_30,
          ContractFiles.JSON_31, ContractFiles.SWAGGER_STOCK,
          ContractFiles.POSTMAN_21, ContractFiles.wsdl(), WRONG_TYPE)) {
        answers.append(read(id, CONTRACT, content, operationsOf(id, content))
            .asString());
      }
      for (String broken : List.of("{\"s3gr3d0\":", "s3gr3d0: [",
          "<s3gr3d0 a=>", ContractFiles.brokenWsdl(), "nome: s3gr3d0",
          "swagger: s3gr3d0", BROKEN_SWAGGER)) {
        answers.append(
            read(id, CONTRACT, broken, List.of()).asString());
      }
      log.mark(END_OF_CAPTURE);
    } finally {
      log.stop();
    }

    assertTrue(log.text().contains(END_OF_CAPTURE), log.text());
    assertFalse(log.text().contains(ContractFiles.SECRET), log.text());
    assertFalse(answers.toString().contains(ContractFiles.SECRET),
        answers::toString);
  }

  @Test
  void neverLogsTheNamesOfTheFile() {
    String id = createdId("Pedidos");
    CapturedLog log = CapturedLog.start();
    try {
      assertEquals(200,
          read(id, CONTRACT, ContractFiles.YAML_30,
              List.of(ContractFiles.RESERVE)).statusCode());
      log.mark(END_OF_CAPTURE);
    } finally {
      log.stop();
    }

    assertTrue(log.text().contains(END_OF_CAPTURE), log.text());
    for (String name : List.of("estoque.yaml", "Estoque", "produtos",
        "quantidade")) {
      assertFalse(log.text().contains(name), log.text());
    }
  }
}
