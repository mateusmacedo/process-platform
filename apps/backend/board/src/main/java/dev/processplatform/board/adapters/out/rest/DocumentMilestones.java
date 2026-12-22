package dev.processplatform.board.adapters.out.rest;

import java.util.LinkedHashSet;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Os marcos do desenho de uma versão publicada: o {@code data.milestone} de
 * cada nó, inclusive dos canvases internos dos subprocessos
 * ({@code data.process}), como o painel os lia; o processo chamado por outra
 * versão ({@code data.called}) fica de fora.
 */
final class DocumentMilestones {

  private DocumentMilestones() {
  }

  static Set<String> of(JsonNode document) {
    Set<String> found = new LinkedHashSet<>();
    if (document != null) {
      collect(document.path("graph"), found);
    }
    return found;
  }

  private static void collect(JsonNode level, Set<String> found) {
    for (JsonNode node : level.path("nodes")) {
      JsonNode data = node.path("data");
      String milestone = data.path("milestone").asText("").strip();
      if (!milestone.isEmpty()) {
        found.add(milestone);
      }
      JsonNode inner = data.path("process");
      if (inner.isObject()) {
        collect(inner, found);
      }
    }
  }
}
