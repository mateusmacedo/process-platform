package dev.playground.access.core.access.application.service;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

/**
 * Lista os workspaces em páginas, por nome: quem administra a plataforma
 * percorre todos; os demais recebem, numa página só, aqueles de que participam.
 *
 * WHY: esses só recebem página sem cursor seguinte, então um cursor vindo
 * deles não saiu desta lista e é entrada inválida.
 */
public final class ListWorkspaces {

  public static final int PAGE_SIZE = 20;

  public record Command(Actor actor, String cursor) {

    public Command {
      Objects.requireNonNull(actor, "actor");
    }
  }

  /** Uma página; {@code nextCursor} é nulo na última. */
  public record Page(List<WorkspaceAccess> workspaces, String nextCursor) {

    public Page {
      workspaces = List.copyOf(workspaces);
    }
  }

  private final Workspaces workspaces;
  private final ListMyWorkspaces listMyWorkspaces;

  public ListWorkspaces(Workspaces workspaces,
      ListMyWorkspaces listMyWorkspaces) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.listMyWorkspaces = Objects.requireNonNull(listMyWorkspaces,
        "listMyWorkspaces");
  }

  public Uni<Page> execute(Command command) {
    Actor actor = command.actor();
    if (actor.platformAdmin()) {
      return everyWorkspace(actor, command.cursor());
    }
    if (command.cursor() != null && !command.cursor().isBlank()) {
      return Uni.createFrom().failure(
          AccessError.invalidInput("Cursor da lista de workspaces inválido"));
    }
    return listMyWorkspaces.execute(actor.person())
        .map(mine -> new Page(mine, null));
  }

  private Uni<Page> everyWorkspace(Actor administrator, String cursor) {
    return workspaces.list(new Workspaces.Listing(cursor, PAGE_SIZE))
        .map(found -> new Page(found.workspaces().stream()
            .map(workspace -> WorkspaceAccess.administeredBy(administrator,
                workspace))
            .toList(), found.nextCursor()));
  }
}
