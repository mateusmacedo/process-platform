package dev.playground.access.core.access.application.service;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

/**
 * Busca pessoas por nome ou e-mail, para incluí-las num workspace.
 *
 * WHY: o cadastro de pessoas é de toda a plataforma; só quem administra a
 * plataforma ou gerencia membros em algum workspace precisa procurar nele.
 */
public final class SearchPeople {

  public static final int PAGE_SIZE = 20;
  public static final int MAX_TEXT_LENGTH = 100;

  public record Command(Actor actor, String text, String cursor) {

    public Command {
      Objects.requireNonNull(actor, "actor");
    }
  }

  private final ListMyWorkspaces listMyWorkspaces;
  private final People people;

  public SearchPeople(ListMyWorkspaces listMyWorkspaces, People people) {
    this.listMyWorkspaces = Objects.requireNonNull(listMyWorkspaces,
        "listMyWorkspaces");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<People.Results> execute(Command command) {
    return allowed(command.actor())
        .map(ignored -> searchText(command.text()))
        .flatMap(text -> people
            .search(new People.Search(text, command.cursor(), PAGE_SIZE)));
  }

  private static String searchText(String text) {
    String stripped = text == null ? "" : text.strip();
    if (stripped.isEmpty()) {
      throw AccessError.invalidInput("Informe um nome ou e-mail para buscar");
    }
    if (stripped.length() > MAX_TEXT_LENGTH) {
      throw AccessError.invalidInput("A busca aceita até " + MAX_TEXT_LENGTH
          + " caracteres");
    }
    return stripped;
  }

  private Uni<Boolean> allowed(Actor actor) {
    if (actor.platformAdmin()) {
      return Uni.createFrom().item(true);
    }
    return listMyWorkspaces.execute(actor.person())
        .map(SearchPeople::requireMemberManagement);
  }

  private static boolean requireMemberManagement(List<WorkspaceAccess> mine) {
    boolean managesMembers = mine.stream().anyMatch(access -> access
        .permissions().contains(Permission.MEMBERS_MANAGE));
    if (!managesMembers) {
      throw AccessError.forbidden(
          "Só quem gerencia membros de um workspace pode buscar pessoas");
    }
    return true;
  }
}
