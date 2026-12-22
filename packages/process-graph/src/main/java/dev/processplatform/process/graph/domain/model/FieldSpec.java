package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/** Um campo de configuração no catálogo de um tipo de nó. */
public record FieldSpec(NodeField field, Requirement requirement) {

  public FieldSpec {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(requirement, "requirement");
  }
}
