package dev.processplatform.integration.persistence;

import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** O texto JSON de um objeto de texto, como o corpo do fato na outbox. */
final class JsonText {

  private static final ObjectMapper JSON = new ObjectMapper();

  private JsonText() {
  }

  /**
   * WHY: o nó de objeto só guarda texto, e o texto dele sai como JSON válido sem
   * exceção checada; por isso a serialização não tem caminho de falha.
   */
  static String object(Map<String, String> fields) {
    ObjectNode node = JSON.createObjectNode();
    fields.forEach(node::put);
    return node.toString();
  }
}
