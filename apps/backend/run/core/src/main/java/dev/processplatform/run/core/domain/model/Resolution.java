package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * A resolução que vai ao motor: o incidente, a ativação dele, o que a pessoa
 * pediu e {@code uncheckedFields}, os ids de campo e os endereços de célula que
 * passam sem conferência ou por exceção.
 */
public record Resolution(IncidentId incident, ActivationId activation,
    ResolutionRequest request, List<String> uncheckedFields) {

  public Resolution {
    Objects.requireNonNull(incident, "incident");
    Objects.requireNonNull(activation, "activation");
    Objects.requireNonNull(request, "request");
    uncheckedFields = List.copyOf(uncheckedFields);
  }

  /** A resolução com tudo conferido. */
  public Resolution(IncidentId incident, ActivationId activation,
      ResolutionRequest request) {
    this(incident, activation, request, List.of());
  }
}
