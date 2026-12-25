package dev.processplatform.process.core.domain.model;

import java.util.Set;

/**
 * O que uma versão usa do workspace e a publicação grava no índice de uso: as
 * conexões dos blocos e dos campos (ADR 0044) e os parceiros dos participantes
 * da colaboração (ADR 0059). Enquanto a versão existe, nenhum deles sai.
 */
public record VersionUses(Set<ConnectionId> connections,
    Set<PartnerId> partners) {

  public VersionUses {
    connections = Set.copyOf(connections);
    partners = Set.copyOf(partners);
  }
}
