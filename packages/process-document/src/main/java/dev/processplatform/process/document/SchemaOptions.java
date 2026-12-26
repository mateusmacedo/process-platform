package dev.processplatform.process.document;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.StructureLimits;

/** A lista fechada de um esquema: o {@code enum} só de textos. */
final class SchemaOptions {

  private SchemaOptions() {
  }

  /** Os valores que a estrutura aceita; vazia quando a lista não cabe. */
  static List<String> accepted(JsonNode schema) {
    List<String> options = texts(schema);
    return StructureLimits.acceptsOptions(options) ? options : List.of();
  }

  /**
   * Os valores, sem repetição e sem o {@code null}; vazia quando algum não é
   * texto.
   */
  static List<String> texts(JsonNode schema) {
    Set<String> texts = new LinkedHashSet<>();
    for (JsonNode option : schema.path(StructureReader.ENUM)) {
      if (option.isTextual()) {
        texts.add(option.textValue());
      } else if (!option.isNull()) {
        return List.of();
      }
    }
    return List.copyOf(texts);
  }
}
