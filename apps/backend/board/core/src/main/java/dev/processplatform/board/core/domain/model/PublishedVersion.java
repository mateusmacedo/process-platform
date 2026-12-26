package dev.processplatform.board.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A versão publicada de um processo como o serviço {@code process} a
 * descreve ao vínculo: se ainda aceita novos inícios ({@code active}), os
 * marcos que as etapas dela alcançam, pelo nome, e os Inícios do nível de
 * cima, na ordem do desenho.
 */
public record PublishedVersion(ProcessVersionRef ref, boolean active,
    Set<String> milestones, List<ProcessStart> starts) {

  public PublishedVersion {
    Objects.requireNonNull(ref, "ref");
    milestones = Set.copyOf(milestones);
    starts = List.copyOf(starts);
  }

  public boolean hasMilestone(String milestone) {
    return milestones.contains(milestone);
  }

  public Optional<ProcessStart> start(String nodeId) {
    return starts.stream().filter(start -> start.nodeId().equals(nodeId))
        .findFirst();
  }

  /** Os Inícios sem gatilho, por onde a pessoa e a coluna começam. */
  public List<ProcessStart> plainStarts() {
    return startsThat(true);
  }

  /** Os Inícios que um evento dispara. */
  public List<ProcessStart> eventStarts() {
    return startsThat(false);
  }

  private List<ProcessStart> startsThat(boolean plain) {
    List<ProcessStart> found = new ArrayList<>();
    for (ProcessStart start : starts) {
      if (start.isPlain() == plain) {
        found.add(start);
      }
    }
    return found;
  }
}
