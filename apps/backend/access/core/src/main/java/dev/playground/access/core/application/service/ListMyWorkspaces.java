package dev.playground.access.core.application.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import dev.playground.access.core.domain.model.Grants;
import dev.playground.access.core.domain.model.Membership;
import dev.playground.access.core.domain.model.PersonId;
import dev.playground.access.core.domain.port.out.Memberships;
import dev.playground.access.core.domain.port.out.Roles;
import dev.playground.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

public final class ListMyWorkspaces {

  // WHY: cada workspace custa duas leituras; o teto evita disparar todas de uma
  // vez para quem participa de muitos.
  private static final int CONCURRENCY = 4;
  // WHY: a mesma ordem da porta Workspaces: por nome, sem diferenciar
  // maiúsculas, com desempate pelo id.
  private static final Comparator<WorkspaceAccess> BY_NAME = Comparator
      .comparing((WorkspaceAccess access) -> access.workspace().name().strip()
          .toLowerCase(Locale.ROOT))
      .thenComparing(access -> access.workspace().id().value());

  private final Workspaces workspaces;
  private final Roles roles;
  private final Memberships memberships;

  public ListMyWorkspaces(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  public Uni<List<WorkspaceAccess>> execute(PersonId person) {
    Objects.requireNonNull(person, "person");
    return memberships.of(person).flatMap(this::accessToEach);
  }

  private Uni<List<WorkspaceAccess>> accessToEach(List<Membership> mine) {
    List<Membership> joined = mine.stream()
        .filter(membership -> !membership.pending()).toList();
    if (joined.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    List<Uni<Optional<WorkspaceAccess>>> lookups = joined.stream()
        .map(this::accessTo).toList();
    return Uni.join().all(lookups).usingConcurrencyOf(CONCURRENCY)
        .andFailFast().map(ListMyWorkspaces::presentByName);
  }

  private static List<WorkspaceAccess> presentByName(
      List<Optional<WorkspaceAccess>> found) {
    return found.stream().flatMap(Optional::stream).sorted(BY_NAME).toList();
  }

  // NOTE: um vínculo cujo workspace sumiu é ignorado, em vez de derrubar a
  // lista inteira.
  private Uni<Optional<WorkspaceAccess>> accessTo(Membership membership) {
    return workspaces.find(membership.workspace()).onItem().ifNotNull()
        .transformToUni(workspace -> roles.in(workspace.id())
            .map(found -> new WorkspaceAccess(workspace,
                Grants.permissionsOf(membership.roles(), found))))
        .map(Optional::ofNullable);
  }
}
