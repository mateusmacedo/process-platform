package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Grants;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * NOTE: quem administra a plataforma recebe todos os workspaces; os demais,
 * aqueles de que participam.
 */
public final class ListWorkspaces {

  private static final Comparator<WorkspaceAccess> BY_NAME = Comparator
      .comparing(access -> access.workspace().name());

  private final Workspaces workspaces;
  private final ListMyWorkspaces listMyWorkspaces;

  public ListWorkspaces(Workspaces workspaces,
      ListMyWorkspaces listMyWorkspaces) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.listMyWorkspaces = Objects.requireNonNull(listMyWorkspaces,
        "listMyWorkspaces");
  }

  public Uni<List<WorkspaceAccess>> execute(Actor actor) {
    Objects.requireNonNull(actor, "actor");
    if (!actor.platformAdmin()) {
      return listMyWorkspaces.execute(actor.person());
    }
    return workspaces.all().map(all -> all.stream()
        .map(workspace -> accessOf(actor, workspace)).sorted(BY_NAME)
        .toList());
  }

  private static WorkspaceAccess accessOf(Actor administrator,
      Workspace workspace) {
    return WorkspaceAccess.of(
        Grants.of(workspace, List.of(), administrator, Optional.empty()));
  }
}
