package dev.processplatform.process.adapters.in.rest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.document.InvalidDocument;
import dev.processplatform.process.graph.domain.model.Graph;

/**
 * A fronteira entre o documento do editor, que viaja como JSON nos corpos, e
 * o {@link ProcessDocument} do núcleo, que o guarda como texto.
 */
public final class ProcessDocuments {

  private static final ObjectMapper JSON = new ObjectMapper();

  private ProcessDocuments() {
  }

  /** Lê o documento do corpo; a estrutura quebrada recusa com 400. */
  static ProcessDocument read(JsonNode body) {
    return new ProcessDocument(graphOf(body), body.toString());
  }

  /**
   * O grafo do documento; a recusa da lib vira {@code invalid_input}, com a
   * mensagem que diz o trecho.
   */
  public static Graph graphOf(JsonNode document) {
    try {
      return GraphDocument.read(document).graph();
    } catch (InvalidDocument invalid) {
      throw ProcessError.invalidInput(invalid.getMessage());
    }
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
