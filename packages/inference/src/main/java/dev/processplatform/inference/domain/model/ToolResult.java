package dev.processplatform.inference.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * O que volta ao modelo, sempre como resultado de ferramenta e nunca como
 * instrução. A recusa leva um código estável, sem texto livre.
 */
public record ToolResult(Map<String, Object> value, boolean refused) {

  private static final String CODE = "code";

  public ToolResult {
    value = Collections.unmodifiableMap(new LinkedHashMap<>(value));
  }

  public static ToolResult of(Map<String, Object> value) {
    return new ToolResult(value, false);
  }

  public static ToolResult refused(String code) {
    return new ToolResult(Map.of(CODE, code), true);
  }

  /** O código da recusa; vazio quando a ferramenta atendeu. */
  public String refusalCode() {
    return refused ? String.valueOf(value.getOrDefault(CODE, "")) : "";
  }
}
