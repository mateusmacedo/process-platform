package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * Uma ligação acrescentada, removida ou trocada (mesmo id, outra origem,
 * porta, destino ou rótulo) entre duas revisões; {@code description} é
 * "Conexão de X para Y", com o rótulo quando houver.
 */
public record EdgeChange(String edgeId, String description,
    RevisionChange change) {

  public EdgeChange {
    Objects.requireNonNull(edgeId, "edgeId");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(change, "change");
  }
}
