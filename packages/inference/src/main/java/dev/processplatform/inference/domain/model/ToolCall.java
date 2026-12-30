package dev.processplatform.inference.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Uma chamada pedida pelo modelo. O identificador, o nome e os argumentos são
 * texto do modelo: nada daqui vai para log, medida ou trace sem conferência.
 */
public record ToolCall(String callId, String name,
    Map<String, Object> arguments) {

  public ToolCall {
    Objects.requireNonNull(callId, "callId");
    Objects.requireNonNull(name, "name");
    arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
  }
}
