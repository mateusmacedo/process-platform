package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Uma porta de saída fixa no catálogo de um tipo de nó.
 *
 * <p>
 * NOTE: {@code label} falta na saída única, e {@code presentWith} diz o campo
 * que precisa estar preenchido para a porta existir ({@code expired} só
 * existe com prazo), ou {@code null} quando ela existe sempre.
 */
public record PortSpec(String id, PortMeaning meaning, String label,
    NodeField presentWith) {

  public PortSpec {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(meaning, "meaning");
  }
}
