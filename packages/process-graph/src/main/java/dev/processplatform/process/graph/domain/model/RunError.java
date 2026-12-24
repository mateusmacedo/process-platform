package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Um erro do BPMN em propagação: o código pelo qual a borda o casa, o nome e a
 * carga. {@code code} é {@code null} no erro sem {@code errorCode}, que só a
 * borda sem código captura.
 */
public record RunError(String code, String name,
    Map<String, Object> values) {

  public RunError {
    Objects.requireNonNull(name, "name");
    values = values == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
