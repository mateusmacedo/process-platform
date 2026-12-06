package dev.playground.board.adapters.in.rest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.core.domain.model.LegacyValue;
import java.util.Optional;

/**
 * O JSON que o serviço guarda e devolve sem ler: o corpo dos fatos no
 * histórico e os campos de transição. A gravação guarda o texto compacto do
 * valor que chegou, e a leitura o devolve como o mesmo valor JSON.
 */
final class RawJson {

  private static final ObjectMapper JSON = new ObjectMapper();

  private RawJson() {
  }

  static JsonNode read(String text) {
    try {
      return JSON.readTree(text);
    } catch (JsonProcessingException unreadable) {
      throw new IllegalStateException("JSON gravado ilegível", unreadable);
    }
  }

  static JsonNode readOrNull(Optional<String> text) {
    return text.map(RawJson::read).orElse(null);
  }

  /** O valor do campo de transição, que precisa ser um objeto JSON. */
  static LegacyValue legacyValue(LegacyField field, JsonNode value) {
    if (value == null || !value.isObject()) {
      throw BoardError.invalidInput(
          "O campo " + field.jsonName() + " precisa ser um objeto JSON");
    }
    return new LegacyValue(field, value.toString());
  }
}
