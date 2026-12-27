package dev.processplatform.process.adapters.out.contract;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * As referências de um documento para fora dele. Nenhuma é buscada: a leitura
 * só diz quantas ignorou.
 */
final class ExternalReferences {

  private ExternalReferences() {
  }

  static int countIn(JsonNode node) {
    JsonNode reference = node.path(SchemaParts.REF);
    int found = reference.isTextual()
        && !reference.textValue().startsWith("#") ? 1 : 0;
    for (JsonNode child : node) {
      found += countIn(child);
    }
    return found;
  }
}
