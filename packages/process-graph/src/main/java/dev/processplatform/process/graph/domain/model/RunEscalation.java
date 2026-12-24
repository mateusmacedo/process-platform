package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Uma escalação lançada: o código pelo qual casa com a captura, o nome
 * declarado e a carga.
 */
public record RunEscalation(String code, String name,
    Map<String, Object> values) {

  public RunEscalation {
    Objects.requireNonNull(name, "name");
    values = values == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
