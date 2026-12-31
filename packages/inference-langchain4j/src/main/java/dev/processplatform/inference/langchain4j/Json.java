package dev.processplatform.inference.langchain4j;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** A leitura e a escrita de JSON do adaptador. */
final class Json {

  private static final ObjectMapper MAPPER = new ObjectMapper()
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

  private static final TypeReference<LinkedHashMap<String, Object>> OBJECT = new TypeReference<>() {
  };

  private Json() {
  }

  static String write(Object value) {
    try {
      return MAPPER.writeValueAsString(value);
    } catch (JsonProcessingException cause) {
      throw new IllegalArgumentException("o valor não vira JSON", cause);
    }
  }

  /** Vazio quando o texto não é JSON. */
  static Optional<JsonNode> tree(String text) {
    if (text == null) {
      return Optional.empty();
    }
    try {
      return Optional.ofNullable(MAPPER.readTree(text));
    } catch (JsonProcessingException cause) {
      return Optional.empty();
    }
  }

  /** Vazio quando o texto não é um objeto JSON inteiro. */
  static Optional<Map<String, Object>> object(String text) {
    return tree(text).filter(JsonNode::isObject)
        .map(node -> MAPPER.convertValue(node, OBJECT));
  }
}
