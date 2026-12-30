package dev.processplatform.inference;

import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.port.out.InferenceTool;

/** A ferramenta e a definição que o laço leu dela uma vez. */
record RegisteredTool(InferenceTool tool, ToolDefinition definition) {
}
