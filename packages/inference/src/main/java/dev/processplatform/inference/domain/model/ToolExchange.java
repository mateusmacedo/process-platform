package dev.processplatform.inference.domain.model;

import java.util.Objects;

/** Uma chamada e o que ela recebeu de volta. */
public record ToolExchange(ToolCall call, ToolResult result) {

  public ToolExchange {
    Objects.requireNonNull(call, "call");
    Objects.requireNonNull(result, "result");
  }
}
