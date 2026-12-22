package dev.processplatform.board.adapters.in.rest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * O JSON que o serviço guarda e devolve sem ler: o corpo dos fatos no
 * histórico, devolvido como o mesmo valor JSON que foi gravado.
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
}
