package dev.processplatform.inference;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.InferenceTool;
import dev.processplatform.inference.domain.port.out.TurnGate;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;

/**
 * O laço entre o modelo e as ferramentas de um pedido (ADR 0065).
 *
 * <p>
 * NOTE: as ferramentas oferecidas são as registradas aqui, no lugar das que o
 * pedido trouxer; o histórico que ele trouxer é o de onde o laço continua.
 */
public final class ToolLoop {

  private final TurnInference inference;
  private final Map<String, RegisteredTool> tools;
  private final TurnGate gate;
  private final LoopLimits limits;

  public ToolLoop(TurnInference inference, List<InferenceTool> tools,
      TurnGate gate, LoopLimits limits) {
    this.inference = Objects.requireNonNull(inference, "inference");
    this.tools = byName(tools);
    this.gate = Objects.requireNonNull(gate, "gate");
    this.limits = Objects.requireNonNull(limits, "limits");
  }

  public Uni<LoopOutcome> execute(TurnRequest request) {
    return Uni.createFrom().deferred(
        () -> new LoopRun(inference, tools, gate, limits, request).nextTurn());
  }

  private static Map<String, RegisteredTool> byName(List<InferenceTool> tools) {
    Map<String, RegisteredTool> registered = new LinkedHashMap<>();
    for (InferenceTool tool : tools) {
      ToolDefinition definition = tool.definition();
      RegisteredTool earlier = registered.put(definition.name(),
          new RegisteredTool(tool, definition));
      if (earlier != null) {
        throw new IllegalArgumentException(
            "duas ferramentas com o nome " + definition.name());
      }
    }
    return Collections.unmodifiableMap(registered);
  }
}
