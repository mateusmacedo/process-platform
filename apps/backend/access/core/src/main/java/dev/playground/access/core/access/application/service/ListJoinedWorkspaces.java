package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

/**
 * Os workspaces de que quem chama participa; quem administra a plataforma
 * participa de todos, com as permissões de administrador.
 *
 * WHY: sem paginação, para a sessão de quem entra trazer numa leitura só tudo o
 * que a pessoa pode usar. A lista de quem administra cresce com o número de
 * workspaces; a listagem paginada é a do {@link ListWorkspaces}.
 */
public final class ListJoinedWorkspaces {

  private final Workspaces workspaces;
  private final ListMyWorkspaces listMyWorkspaces;

  public ListJoinedWorkspaces(Workspaces workspaces,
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
        .map(workspace -> WorkspaceAccess.administeredBy(actor, workspace))
        .toList());
  }
}
