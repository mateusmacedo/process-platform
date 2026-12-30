package dev.processplatform.inference.domain.port.out;

import java.util.Map;

import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolResult;
import io.smallrye.mutiny.Uni;

/**
 * Uma ferramenta da lista fechada, já presa ao pedido que a criou.
 *
 * <p>
 * NOTE: recebe os argumentos já conferidos contra a forma. O que o modelo pode
 * corrigir volta como recusa; a falha do {@code Uni} interrompe o laço.
 */
public interface InferenceTool {

  ToolDefinition definition();

  Uni<ToolResult> call(Map<String, Object> arguments);
}
