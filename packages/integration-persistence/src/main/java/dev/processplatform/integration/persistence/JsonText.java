package dev.processplatform.integration.persistence;

import java.util.Map;
import java.util.Optional;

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
    return object(fields, Optional.empty());
  }

  /** Os textos e, quando houver, o objeto {@code values} aninhado. */
  static String object(Map<String, String> fields,
      Optional<Map<String, Object>> values) {
    ObjectNode node = JSON.createObjectNode();
    fields.forEach(node::put);
    values.ifPresent(found -> node.set("values", JSON.valueToTree(found)));
    return node.toString();
  }
}
