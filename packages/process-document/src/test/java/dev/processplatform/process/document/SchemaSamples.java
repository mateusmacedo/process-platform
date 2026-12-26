package dev.processplatform.process.document;

import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

/** O que os testes da estrutura e da conversão dividem. */
final class SchemaSamples {

  private static final ObjectMapper JSON = new ObjectMapper();

  private SchemaSamples() {
  }

  static JsonNode json(String text) {
    try {
      return JSON.readTree(text);
    } catch (JsonProcessingException invalid) {
      throw new IllegalArgumentException(invalid);
    }
  }

  /** O documento que declara só o item {@code pedido}, com a estrutura. */
  static ObjectNode documentWith(JsonNode structure) {
    ObjectNode document = (ObjectNode) json("""
        {"version":2,"lanes":[],
         "declarations":{"itemDefinitions":[
          {"id":"pedido","kind":"information","collection":false}]},
         "graph":{"nodes":[],"edges":[]}}
        """);
    ((ObjectNode) document.at("/declarations/itemDefinitions/0"))
        .set("structure", structure);
    return document;
  }

  /** O item {@code pedido}, lido do documento com a estrutura. */
  static ItemDeclaration itemWith(JsonNode structure) {
    return GraphDocument.read(documentWith(structure)).graph().declarations()
        .item("pedido").orElseThrow();
  }

  /** Um esquema de objeto só com as propriedades. */
  static String object(String properties) {
    return "{\"type\":\"object\",\"properties\":{" + properties + "}}";
  }

  /** O código e o caminho de cada ponto que não coube. */
  static List<String> omitted(SchemaConversion conversion) {
    return conversion.omissions().stream()
        .map(omission -> omission.code() + " " + omission.path()).toList();
  }

  /** O texto do ponto que não coube com o código. */
  static String messageOf(SchemaConversion conversion, String code) {
    return conversion.omissions().stream()
        .filter(omission -> omission.code().equals(code)).findFirst()
        .orElseThrow().message();
  }
}
