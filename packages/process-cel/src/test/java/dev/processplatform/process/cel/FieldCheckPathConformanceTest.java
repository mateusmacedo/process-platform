package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.FieldCheck;

class FieldCheckPathConformanceTest {

  @Test
  void theDrawingAcceptsTheSameAndOnlyTheSharedPaths() {
    JsonNode paths = ConformanceCases.read("field-check-cases.json")
        .get("paths");
    List<String> wrong = new ArrayList<>();
    paths.forEach(found -> {
      String path = found.get("path").asText();
      boolean valid = new FieldCheck("c-1", path, "Recusado", null)
          .hasValidPath();
      if (valid != found.get("valid").asBoolean()) {
        wrong.add(path);
      }
    });

    assertFalse(paths.isEmpty());
    assertEquals(List.of(), wrong);
  }
}
