package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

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
class SchemaConversionsResourceTest extends ResourceTestBase {

  static final String CONVERSIONS = WS + "/schema-conversions";

  static final String ORDER = """
      {"$schema":"https://json-schema.org/draft/2020-12/schema",
       "description":"O pedido da loja.","type":"object","properties":{
        "numero":{"type":"integer","title":"Número"},
        "endereco":{"$ref":"#/$defs/Endereco"},
        "itens":{"type":"array","items":{"type":"object","properties":{
          "sku":{"type":"string"},"preco":{"type":"number"}},
          "required":["sku"]}},
        "pagamento":{"oneOf":[{"type":"string"},{"type":"number"}]}},
       "required":["numero"],
       "$defs":{"Endereco":{"type":"object","properties":{
         "rua":{"type":"string"}}}}}
      """;

  private static final String CYCLE = """
      {"$ref":"#/definitions/Pessoa","definitions":{"Pessoa":{
        "type":"object","properties":{"nome":{"type":"string"},
          "chefe":{"$ref":"#/definitions/Pessoa"},
          "equipe":{"type":"array",
           "items":{"$ref":"#/definitions/Pessoa"}}}}}}
      """;

  private static final String REFUSED_NAMES = """
      {"properties":{"preço":{"type":"number"},"a-b":{"type":"string"},
        "cliente":{"$ref":"https://outro.com/cliente.json"},
        "nota":{"type":"string","enum":["a","b"]}}}
      """;

  static Response convert(String schema) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("schema", schema)).post(CONVERSIONS);
  }

  /** Mais objetos e mais campos do que a estrutura aceita. */
  private static String beyondTheLimits() {
    StringBuilder fields = new StringBuilder("\"x\":{\"type\":\"string\"}");
    for (int index = 0; index < 35; index++) {
      fields.append(",\"c").append(index).append("\":{\"type\":\"date\"}")
          .append(",\"t").append(index).append("\":{\"type\":\"string\"}");
    }
    String object = "{\"type\":\"object\",\"properties\":{" + fields + "}}";
    StringBuilder objects = new StringBuilder("\"o\":" + object);
    for (int index = 0; index < 9; index++) {
      objects.append(",\"o").append(index).append("\":").append(object);
    }
    return "{\"properties\":{" + objects + "}}";
  }

  static Stream<String> files() {
    return Stream.of(ORDER, CYCLE, REFUSED_NAMES, beyondTheLimits());
  }

  /** O documento que declara a estrutura que a conversão devolveu. */
  private static JsonNode declaring(String structure) {
    ObjectNode document = ProcessDocuments.toJson(Documents.VALID)
        .deepCopy();
    ObjectNode item = document.putObject("declarations")
        .putArray("itemDefinitions").addObject().put("id", "pedido")
        .put("kind", "information").put("collection", false);
    item.set("structure", ProcessDocuments.toJson(structure).get("structure"));
    return document;
  }

  @Test
  void convertsTheFileInTheFormatOfTheDocument() {
    convert(ORDER).then().statusCode(200)
        .body("structure.type", equalTo("object"))
        .body("structure.required", equalTo(List.of("numero")))
        .body("structure.properties.numero",
            equalTo(Map.of("type", "number", "title", "Número")))
        .body("structure.properties.endereco.properties.rua.type",
            equalTo("string"))
        .body("structure.properties.itens.items.required",
            equalTo(List.of("sku")))
        .body("structure.properties.itens.items.properties.preco.type",
            equalTo("number"))
        .body("collection", equalTo(false))
        .body("description", equalTo("O pedido da loja."))
        .body("omissions",
            equalTo(List.of(Map.of("code", "keyword-not-supported", "path",
                "pagamento", "message", "O campo \"pagamento\" usa"
                    + " \"oneOf\", que não cabe na estrutura, e ficou de"
                    + " fora."))));
  }

  @Test
  void answersACollectionWithoutADescription() {
    convert("{\"type\":\"array\",\"items\":" + REFUSED_NAMES + "}").then()
        .statusCode(200).body("collection", equalTo(true))
        .body("description", nullValue())
        .body("structure.properties", equalTo(Map.of("nota",
            Map.of("type", "string", "enum", List.of("a", "b")))));
  }

  @ParameterizedTest
  @MethodSource("files")
  void answersAStructureThatTheValidationAccepts(String file) {
    String id = createdId("Pedidos");
    String converted = convert(file).then().statusCode(200).extract()
        .asString();

    given().contentType(ContentType.JSON)
        .body(Map.of("document", declaring(converted)))
        .post(PROCESSES + "/" + id + "/validations").then().statusCode(200)
        .body("issues", empty());
  }

  @Test
  void savesNothing() {
    convert(ORDER).then().statusCode(200);

    given().get(PROCESSES).then().statusCode(200).body("items", empty());
  }

  @Test
  void refusesTheFileThatCannotBeConvertedWithTheReason() {
    Map<String, String> refusals = Map.of("{",
        "O arquivo não é um JSON válido.", "{\"type\":\"string\"}",
        "O arquivo precisa descrever um objeto ou uma lista de objetos.",
        " ".repeat(512_000) + "{}",
        "O arquivo tem mais de 512000 caracteres.");

    refusals.forEach((file, message) -> convert(file).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"))
        .body("error.message", equalTo(message)));
  }

  @Test
  void refusesTheRequestWithoutAFile() {
    convert(" ").then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
    given().contentType(ContentType.JSON).body(Map.of("other", 1))
        .post(CONVERSIONS).then().statusCode(400)
        .body("error.code", equalTo("invalid_input"));
  }

  @Test
  void refusesAPersonWithoutThePermissionToRead() {
    grant(List.of("workspace:manage"));

    convert(ORDER).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  void neverLogsWhatTheFileSays() {
    CapturedLog log = CapturedLog.start();
    try {
      assertEquals(200, convert(ORDER.replace("Número", "s3gr3d0"))
          .statusCode());
      assertEquals(400, convert("{\"s3gr3d0\":").statusCode());
      log.mark("fim da captura");
    } finally {
      log.stop();
    }

    assertTrue(log.text().contains("fim da captura"), log.text());
    assertFalse(log.text().contains("s3gr3d0"), log.text());
  }
}
