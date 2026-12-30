package dev.processplatform.inference.domain.model;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O pedido de uma volta ao modelo.
 *
 * <p>
 * WHY: as instruções são do serviço; a entrada e os resultados das ferramentas
 * são dado. Ficam em campos separados, e o adaptador nunca junta os resultados
 * às instruções (ADR 0065).
 */
public record TurnRequest(InferenceProvider provider, String instructions,
    Map<String, Object> input, List<ToolDefinition> tools,
    List<PastTurn> history, int maxOutputTokens, Duration timeout) {

  public TurnRequest {
    Objects.requireNonNull(provider, "provider");
    Objects.requireNonNull(instructions, "instructions");
    Objects.requireNonNull(timeout, "timeout");
    if (maxOutputTokens < 1) {
      throw new IllegalArgumentException("a resposta precisa de tokens");
    }
    input = Collections.unmodifiableMap(new LinkedHashMap<>(input));
    tools = List.copyOf(tools);
    history = List.copyOf(history);
  }
}
