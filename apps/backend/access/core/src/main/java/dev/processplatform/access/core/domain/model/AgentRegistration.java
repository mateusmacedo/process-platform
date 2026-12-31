package dev.processplatform.access.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O cadastro que quem administra o espaço pede, ainda sem conferir: o
 * fornecedor, os dados e as ações chegam como texto, para a recusa dizer o
 * campo.
 */
public record AgentRegistration(String name, PersonId supervisor,
    String profileName, int profileVersion, String provider,
    List<String> reads, List<String> writes, List<String> actions) {

  public AgentRegistration {
    Objects.requireNonNull(supervisor, "supervisor");
    Objects.requireNonNull(profileName, "profileName");
    Objects.requireNonNull(provider, "provider");
    reads = List.copyOf(reads);
    writes = List.copyOf(writes);
    actions = List.copyOf(actions);
  }
}
