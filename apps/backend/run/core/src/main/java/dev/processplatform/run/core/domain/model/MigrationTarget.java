package dev.processplatform.run.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O destino de uma migração: o processo e a versão publicada que a execução
 * nova roda, e as chaves dos marcos que essa versão exige no cartão.
 */
public record MigrationTarget(ProcessRef to, Optional<PublishedVersion> version,
    List<String> milestones) {

  public MigrationTarget {
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(version, "version");
    milestones = List.copyOf(milestones);
  }
}
