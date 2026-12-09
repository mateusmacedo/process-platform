package dev.playground.process.adapters.in.rest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.process.core.domain.model.ProcessDocument;

/**
 * A fronteira entre o documento do editor, que viaja como JSON nos corpos, e
 * o {@link ProcessDocument} do núcleo, que o guarda como texto.
 */
final class ProcessDocuments {

  private static final ObjectMapper JSON = new ObjectMapper();

  private ProcessDocuments() {
  }

  /** Lê o documento do corpo; a estrutura quebrada recusa com 400. */
  static ProcessDocument read(JsonNode body) {
    return new ProcessDocument(GraphDocument.read(body).graph(),
        body.toString());
  }

  /** O documento gravado, de volta como valor JSON do corpo. */
  static JsonNode toJson(String stored) {
    try {
      return JSON.readTree(stored);
    } catch (JsonProcessingException unreadable) {
      throw new IllegalStateException("documento gravado ilegível",
          unreadable);
    }
  }
}
