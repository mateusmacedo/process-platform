package dev.processplatform.board.core.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import io.smallrye.mutiny.Uni;

/**
 * As versões publicadas que cada teste dá ao {@code process}; a que não foi
 * dada não está publicada, e {@code failWith} faz toda consulta falhar.
 */
class FixedProcessVersions implements ProcessVersions {

  private final Map<ProcessVersionRef, PublishedVersion> published = new HashMap<>();
  private RuntimeException failure;
  private int lookups;

  FixedProcessVersions publish(ProcessVersionRef ref, boolean active,
      String... milestones) {
    published.put(ref, new PublishedVersion(ref, active, Set.of(milestones),
        List.of()));
    return this;
  }

  /** A versão publicada com esses Inícios e sem marcos. */
  FixedProcessVersions publishStarting(ProcessVersionRef ref,
      ProcessStart... starts) {
    published.put(ref,
        new PublishedVersion(ref, true, Set.of(), List.of(starts)));
    return this;
  }

  void failWith(RuntimeException error) {
    failure = error;
  }

  int lookups() {
    return lookups;
  }

  @Override
  public Uni<PublishedVersion> find(WorkspaceId workspace,
      ProcessVersionRef ref) {
    return Uni.createFrom().item(() -> {
      lookups++;
      if (failure != null) {
        throw failure;
      }
      return published.get(ref);
    });
  }
}
