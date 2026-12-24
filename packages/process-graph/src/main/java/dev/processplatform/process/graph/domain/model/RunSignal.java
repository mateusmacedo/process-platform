package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Um sinal difundido: o nome e os valores da carga, pelo nome do campo. */
public record RunSignal(String name, Map<String, Object> values) {

  public RunSignal {
    Objects.requireNonNull(name, "name");
    values = values == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
