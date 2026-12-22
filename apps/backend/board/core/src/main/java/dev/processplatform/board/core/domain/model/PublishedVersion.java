package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * A versão publicada de um processo como o serviço {@code process} a
 * descreve ao vínculo: se ainda aceita novos inícios ({@code active}) e os
 * marcos que as etapas dela alcançam, pelo nome.
 */
public record PublishedVersion(ProcessVersionRef ref, boolean active,
    Set<String> milestones) {

  public PublishedVersion {
    Objects.requireNonNull(ref, "ref");
    milestones = Set.copyOf(milestones);
  }

  public boolean hasMilestone(String milestone) {
    return milestones.contains(milestone);
  }
}
