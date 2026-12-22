package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * A resolução que vai ao motor: o incidente, a ativação dele e o que a pessoa
 * pediu.
 */
public record Resolution(IncidentId incident, ActivationId activation,
    ResolutionRequest request) {

  public Resolution {
    Objects.requireNonNull(incident, "incident");
    Objects.requireNonNull(activation, "activation");
    Objects.requireNonNull(request, "request");
  }
}
