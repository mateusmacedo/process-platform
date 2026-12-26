package dev.processplatform.process.document;

import static dev.processplatform.process.document.SchemaSamples.itemWith;
import static dev.processplatform.process.document.SchemaSamples.json;
import static dev.processplatform.process.document.SchemaSamples.object;
import static dev.processplatform.process.document.SchemaSamples.omitted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.SchemaConversion;

/** O que entra na estrutura, com arquivos como os que as pessoas trazem. */
class JsonSchemaConverterTest {

  private static final String PURCHASE_ORDER = """
      {"$schema":"https://json-schema.org/draft/2020-12/schema",
       "$id":"https://exemplo.com.br/pedido.json",
       "title":"Pedido de compra",
       "description":"O pedido que a loja manda.",
       "type":"object",
       "properties":{
        "numero":{"type":"integer","title":"Número"},
        "emissao":{"type":"string","format":"date"},
        "canal":{"type":"string","enum":["web","loja"]},
        "urgente":{"type":["boolean","null"]},
        "endereco":{"type":"object","title":"Endereço de entrega",
         "properties":{"rua":{"type":"string"},"cidade":{"type":"string"}},
         "required":["rua"]},
        "itens":{"type":"array","items":{"type":"object",
         "properties":{"produto":{"type":"string"},
          "preco":{"type":"number"}},
         "required":["produto"]}},
        "etiquetas":{"type":"array","items":{"type":"string"}}},
       "required":["numero","urgente","itens"]}
      """;

  /** A estrutura escrita, depois de conferir que o documento a aceita. */
  private static JsonNode structureOf(SchemaConversion conversion) {
    JsonNode written = StructureWriter.write(conversion.structure());
    assertEquals(conversion.structure().fields(), itemWith(written).fields());
    return written;
  }

  @Test
  void convertsAPurchaseOrderWithAddressAndItems() {
    SchemaConversion conversion = JsonSchemaConverter.convert(PURCHASE_ORDER);

    assertEquals(json("""
        {"type":"object","properties":{
          "numero":{"type":"number","title":"Número"},
          "emissao":{"type":"string","format":"date"},
          "canal":{"type":"string","enum":["web","loja"]},
          "urgente":{"type":"boolean"},
          "endereco":{"type":"object","title":"Endereço de entrega",
           "properties":{"rua":{"type":"string"},
            "cidade":{"type":"string"}},
           "required":["rua"]},
          "itens":{"type":"array","items":{"type":"object",
           "properties":{"produto":{"type":"string"},
            "preco":{"type":"number"}},
           "required":["produto"]}},
          "etiquetas":{"type":"array","items":{"type":"string"}}},
         "required":["numero","itens"]}
        """), structureOf(conversion));
    assertFalse(conversion.collection());
    assertEquals("O pedido que a loja manda.", conversion.description());
    assertEquals(List.of("keywords-dropped "), omitted(conversion));
    assertEquals("O esquema entrou sem \"title\", que a estrutura não guarda.",
        conversion.omissions().get(0).message());
  }

  @ParameterizedTest
  @ValueSource(strings = {"$defs", "definitions"})
  void followsTheReferencesToTheDefinitionsOfTheFile(String definitions) {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"$ref":"#/DEFS/Pedido","DEFS":{
          "Pedido":{"type":"object","properties":{
            "entrega":{"$ref":"#/DEFS/Endereco","title":"Entrega"},
            "cobranca":{"$ref":"#/DEFS/Endereco"},
            "itens":{"type":"array","items":{"$ref":"#/DEFS/Item"}}}},
          "Endereco":{"type":"object","title":"Endereço","properties":{
            "rua":{"type":"string"}},"required":["rua"]},
          "Item":{"type":"object","properties":{
            "preco":{"type":"number"}}}}}
        """.replace("DEFS", definitions));

    assertEquals(json("""
        {"type":"object","properties":{
          "entrega":{"type":"object","title":"Entrega","properties":{
            "rua":{"type":"string"}},"required":["rua"]},
          "cobranca":{"type":"object","title":"Endereço","properties":{
            "rua":{"type":"string"}},"required":["rua"]},
          "itens":{"type":"array","items":{"type":"object","properties":{
            "preco":{"type":"number"}}}}}}
        """), structureOf(conversion));
    assertEquals(List.of(), conversion.omissions());
  }

  @Test
  void resolvesTheReferencesInTheDocumentThatCarriesTheSchema() {
    JsonNode contract = json("""
        {"openapi":"3.1.0","components":{"schemas":{
          "Pedido":{"type":"object","properties":{
            "cliente":{"$ref":"#/components/schemas/Cliente"}}},
          "Cliente":{"type":"object","properties":{
            "nome":{"type":"string"}},"required":["nome"]}}}}
        """);
    JsonNode expected = json("""
        {"type":"object","properties":{"cliente":{"type":"object",
          "properties":{"nome":{"type":"string"}},"required":["nome"]}}}
        """);

    SchemaConversion direct = JsonSchemaConverter
        .convert(contract.at("/components/schemas/Pedido"), contract);
    SchemaConversion referred = JsonSchemaConverter.convert(
        json("{\"$ref\":\"#/components/schemas/Pedido\"}"), contract);

    assertEquals(expected, structureOf(direct));
    assertEquals(expected, structureOf(referred));
    assertEquals(List.of(), direct.omissions());
    assertEquals(List.of(), referred.omissions());
  }

  @Test
  void convertsAListOfObjectsInTheRootAsACollection() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"type":"array","description":"Os pedidos do dia.",
         "items":{"type":"object","description":"Um pedido.",
          "properties":{"valor":{"type":"number"}}}}
        """);

    assertTrue(conversion.collection());
    assertEquals(json(object("\"valor\":{\"type\":\"number\"}")),
        structureOf(conversion));
    assertEquals("Os pedidos do dia.", conversion.description());
    assertEquals(List.of("description-dropped "), omitted(conversion));
  }

  @Test
  void keepsTheDescriptionOfTheItemsWhenTheListHasNone() {
    SchemaConversion described = JsonSchemaConverter.convert("""
        {"type":"array","items":{"type":"object","description":"Um pedido.",
          "properties":{"valor":{"type":"number"}}}}
        """);
    SchemaConversion withoutAny = JsonSchemaConverter
        .convert(object("\"valor\":{\"type\":\"number\"}"));

    assertEquals("Um pedido.", described.description());
    assertEquals(List.of(), described.omissions());
    assertNull(withoutAny.description());
  }

  @Test
  void joinsTheFieldsOfThePartsOfAnAllOf() {
    SchemaConversion conversion = JsonSchemaConverter.convert("""
        {"$defs":{"Base":{"type":"object","properties":{
           "id":{"type":"string"},"valor":{"type":"number"}},
           "required":["id"]}},
         "allOf":[{"$ref":"#/$defs/Base"},
          {"type":"object","properties":{"valor":{"type":"number"},
           "nota":{"type":"string"}},"required":["nota"]}]}
        """);

    assertEquals(json("""
        {"type":"object","properties":{"id":{"type":"string"},
          "valor":{"type":"number"},"nota":{"type":"string"}},
         "required":["id","nota"]}
        """), structureOf(conversion));
    assertEquals(List.of(), conversion.omissions());
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
      "{\"type\":\"integer\"}|{\"type\":\"number\"}",
      "{\"type\":[\"integer\",\"number\"]}|{\"type\":\"number\"}",
      "{\"type\":\"boolean\"}|{\"type\":\"boolean\"}",
      "{\"enum\":[\"a\",\"b\",\"a\"]}|{\"type\":\"string\",\"enum\":"
          + "[\"a\",\"b\"]}",
      "{\"properties\":{\"b\":{\"type\":\"string\"}}}|{\"type\":\"object\","
          + "\"properties\":{\"b\":{\"type\":\"string\"}}}",
      "{\"items\":{\"type\":\"boolean\"}}|{\"type\":\"array\",\"items\":"
          + "{\"type\":\"boolean\"}}",
      "{\"type\":\"array\",\"items\":{\"type\":\"integer\"}}|"
          + "{\"type\":\"array\",\"items\":{\"type\":\"number\"}}",
      "{\"type\":\"array\",\"items\":{\"type\":\"string\","
          + "\"format\":\"date\"}}|{\"type\":\"array\",\"items\":"
          + "{\"type\":\"string\",\"format\":\"date\"}}",
      "{\"type\":\"array\",\"items\":{\"enum\":[\"a\"]}}|"
          + "{\"type\":\"array\",\"items\":{\"type\":\"string\","
          + "\"enum\":[\"a\"]}}"})
  void convertsEachTypeOfField(String schema, String expected) {
    SchemaConversion conversion = JsonSchemaConverter
        .convert(object("\"a\":" + schema));

    assertEquals(json(expected),
        structureOf(conversion).at("/properties/a"));
    assertEquals(List.of(), conversion.omissions());
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"type\":[\"string\",\"null\"]}",
      "{\"type\":\"string\",\"enum\":[\"x\",null]}"})
  void doesNotRequireAFieldThatAcceptsNull(String schema) {
    SchemaConversion conversion = JsonSchemaConverter
        .convert("{\"type\":\"object\",\"properties\":{\"a\":" + schema
            + "},\"required\":[\"a\"]}");

    assertFalse(conversion.structure().fields().get(0).required());
    assertEquals(List.of(), conversion.omissions());
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://json-schema.org/draft/2020-12/schema",
      "https://json-schema.org/draft/2019-09/schema",
      "http://json-schema.org/draft-07/schema#",
      "https://json-schema.org/draft-07/schema"})
  void acceptsTheKnownDialects(String dialect) {
    SchemaConversion conversion = JsonSchemaConverter
        .convert("{\"$schema\":\"" + dialect
            + "\",\"properties\":{\"a\":{\"type\":\"string\"}}}");

    assertEquals(1, conversion.structure().fields().size());
    assertEquals(List.of(), conversion.omissions());
  }

  @ParameterizedTest
  @ValueSource(strings = {"#/$defs/Um%20nome", "#/$defs/Um nome",
      "#/$defs/a~1b"})
  void readsTheAddressOfAReferenceAsAUri(String address) {
    SchemaConversion conversion = JsonSchemaConverter
        .convert("{\"type\":\"object\",\"properties\":{\"a\":{\"$ref\":\""
            + address + "\"}},\"$defs\":{\"Um nome\":{\"type\":\"string\"},"
            + "\"a/b\":{\"type\":\"string\"}}}");

    assertEquals(json(object("\"a\":{\"type\":\"string\"}")),
        structureOf(conversion));
  }
}
