package dev.processplatform.inference.langchain4j;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

/** Os eventos do fluxo e o JSON que vai neles. */
final class Sse {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private Sse() {
  }

  static String event(String type, Map<String, ?> data) {
    return "event: " + type + "\ndata: " + json(data) + "\n\n";
  }

  static String json(Object value) {
    try {
      return MAPPER.writeValueAsString(value);
    } catch (JsonProcessingException cause) {
      throw new IllegalArgumentException(cause);
    }
  }

  static JsonNode parse(String text) {
    try {
      return MAPPER.readTree(text);
    } catch (JsonProcessingException cause) {
      throw new IllegalArgumentException(text, cause);
    }
  }

  static String[] join(String[]... parts) {
    return java.util.Arrays.stream(parts)
        .flatMap(java.util.Arrays::stream)
        .toArray(String[]::new);
  }
}
