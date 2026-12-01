package dev.playground.access.core.access.domain.model;

import dev.playground.access.core.AccessError;
import java.util.Objects;
import java.util.Set;

/**
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um vínculo
 * que ainda não foi gravado; a gravação é recusada se outra chegou antes.
 */
public record Membership(WorkspaceId workspace, PersonId person,
    Set<RoleId> roles, long version) {

  private static final long UNSAVED = 0;

  public Membership {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(roles, "roles");
    if (roles.isEmpty()) {
      throw AccessError.invalidInput("O membro precisa de ao menos um papel");
    }
    roles = Set.copyOf(roles);
  }

  public static Membership create(WorkspaceId workspace, PersonId person,
      Set<RoleId> roles) {
    return new Membership(workspace, person, roles, UNSAVED);
  }

  public Membership withRoles(Set<RoleId> newRoles) {
    return new Membership(workspace, person, newRoles, version);
  }
}
