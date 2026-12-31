package dev.processplatform.task.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O texto JSON que o item guarda nas partes aninhadas da tarefa e no corpo da
 * outbox.
 *
 * <p>
 * WHY: o JSON guarda a ordem das listas e dos valores da decisão, e o número
 * decimal sai e volta como {@code BigDecimal}, sem passar por {@code double},
 * como os campos do cartão no {@code board}.
 */
final class JsonText {

  private static final ObjectMapper JSON = JsonMapper.builder()
      .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
      .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN).build();

  private JsonText() {
  }

  static ObjectNode object() {
    return JSON.createObjectNode();
  }

  static ObjectNode tree(Object value) {
    return JSON.valueToTree(value);
  }

  static JsonNode read(String text) {
    try {
      return JSON.readTree(text);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("texto gravado que não é JSON",
          unexpected);
    }
  }

  static String write(Object value) {
    try {
      return JSON.writeValueAsString(value);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("valor sem forma de JSON", unexpected);
    }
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
