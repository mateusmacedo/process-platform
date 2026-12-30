package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.RecentWorkspaces;
import io.smallrye.mutiny.Uni;

/**
 * Os últimos workspaces da pessoa que ela ainda alcança: o excluído e o de que
 * ela saiu ficam de fora.
 */
public final class ListRecentWorkspaces {

  private final RecentWorkspaces recents;

  public ListRecentWorkspaces(RecentWorkspaces recents) {
    this.recents = Objects.requireNonNull(recents, "recents");
  }

  public Uni<List<WorkspaceId>> execute(PersonId person,
      List<WorkspaceAccess> reachable) {
    Set<WorkspaceId> ids = reachable.stream()
        .map(access -> access.workspace().id()).collect(Collectors.toSet());
    return recents.of(person).map(list -> list.among(ids));
  }
}
