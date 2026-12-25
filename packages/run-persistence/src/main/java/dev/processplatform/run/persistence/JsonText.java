package dev.processplatform.run.persistence;

import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O texto JSON que o item guarda nas partes aninhadas da execução e no corpo
 * da outbox. Um item do DynamoDB não guarda a ordem de um mapa, e o JSON
 * guarda a das listas e a dos campos.
 */
final class JsonText {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {
  };

  private JsonText() {
  }

  static ObjectNode object() {
    return JSON.createObjectNode();
  }

  static JsonNode tree(Object value) {
    return JSON.valueToTree(value);
  }

  static String write(Object value) {
    try {
      return JSON.writeValueAsString(value);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("valor sem forma de JSON", unexpected);
    }
  }

  /** Um objeto, com os valores nos tipos que o JSON traz. */
  static Map<String, Object> readObject(String json) {
    return JSON.convertValue(read(json, ObjectNode.class), OBJECT);
  }

  static <T> T read(String json, Class<T> type) {
    try {
      return JSON.readValue(json, type);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("valor gravado fora do JSON",
          unexpected);
    }
  }
}
