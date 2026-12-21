package dev.playground.board.core.application.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import dev.playground.board.core.domain.model.ProcessVersionRef;
import dev.playground.board.core.domain.model.PublishedVersion;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.ProcessVersions;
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
    published.put(ref, new PublishedVersion(ref, active, Set.of(milestones)));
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
