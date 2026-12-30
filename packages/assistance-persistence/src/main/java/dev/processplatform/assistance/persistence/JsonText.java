package dev.processplatform.assistance.persistence;

import java.io.UncheckedIOException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Os valores compostos da tabela, guardados como texto JSON. */
final class JsonText {

  private static final ObjectMapper JSON = new ObjectMapper();

  private JsonText() {
  }

  /** WHY: só recebe listas, mapas e textos, que sempre viram JSON. */
  static String write(Object value) {
    return JSON.valueToTree(value).toString();
  }

  static JsonNode tree(String text) {
    try {
      return JSON.readTree(text);
    } catch (JsonProcessingException broken) {
      throw new UncheckedIOException(broken);
    }
  }

  static <T> T read(String text, TypeReference<T> type) {
    return JSON.convertValue(tree(text), type);
  }
}
