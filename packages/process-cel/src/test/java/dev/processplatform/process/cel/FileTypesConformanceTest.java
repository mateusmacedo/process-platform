package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.FileType;

/** O catálogo de arquivos do Java é o mesmo que o painel lê (ADR 0053). */
class FileTypesConformanceTest {

  private static final JsonNode SHARED = ConformanceCases
      .read("file-types.json");
  private static final int SHARED_MAX_BYTES = SHARED.get("maxBytes").asInt();

  @Test
  void theCatalogIsTheSharedOne() {
    Map<String, Object> expected = new HashMap<>();
    SHARED.get("types").forEach(type -> expected.put(
        type.get("type").asText(),
        ConformanceCases.valuesOf(type.get("extensions"))));
    Map<String, Object> known = new HashMap<>();
    for (FileType type : FileType.values()) {
      known.put(type.value(), type.mediaTypes());
    }

    assertEquals(expected, known);
    assertEquals(SHARED_MAX_BYTES, FileRules.MAX_BYTES);
  }
}
