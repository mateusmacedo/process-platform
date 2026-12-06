package dev.playground.board.adapters.out.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.util.Map;

/**
 * O esquema dos campos do tipo e os valores dos campos do cartão, gravados
 * como texto JSON no item.
 *
 * <p>
 * WHY: o JSON guarda a ordem dos campos do esquema, que é a da tela, e o
 * número decimal sai e volta como {@code BigDecimal}, sem passar por
 * {@code double}; um mapa do DynamoDB não guarda ordem.
 */
final class FieldsJson {

  private static final ObjectMapper JSON = JsonMapper.builder()
      .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
      .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN).build();
  private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {
  };

  private FieldsJson() {
  }

  static String write(Map<String, Object> value) {
    try {
      return JSON.writeValueAsString(value);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("campos sem forma de JSON", unexpected);
    }
  }

  static Map<String, Object> read(String json) {
    try {
      return JSON.readValue(json, OBJECT);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("campos gravados fora do JSON",
          unexpected);
    }
  }
}
