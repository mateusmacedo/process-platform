package dev.processplatform.inference.domain.model;

import java.util.Objects;

/** O que o modelo sabe de uma ferramenta. O tipo não vai ao fornecedor. */
public record ToolDefinition(String name, String description, ToolKind kind,
    OutputShape.ObjectOf input) {

  public ToolDefinition {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(input, "input");
  }
}
