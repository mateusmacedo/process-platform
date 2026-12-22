package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O recibo da resolução que a API registrou: o incidente, o tipo e o instante
 * do pedido; o pedido repetido com a mesma chave recebe o mesmo recibo.
 */
public record ResolutionReceipt(IncidentId incident, ResolutionKind kind,
    Instant requestedAt) {

  public ResolutionReceipt {
    Objects.requireNonNull(incident, "incident");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(requestedAt, "requestedAt");
  }
}
