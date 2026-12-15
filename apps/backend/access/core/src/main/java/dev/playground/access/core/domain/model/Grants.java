package dev.playground.access.core.domain.model;

import dev.playground.access.core.AccessError;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * O que um ator pode fazer num workspace, e as regras de delegação: ninguém
 * concede, edita ou retira permissão que não tem.
 */
public final class Grants {

  private final Workspace workspace;
  private final List<Role> roles;
  private final Set<Permission> held;

  private Grants(Workspace workspace, List<Role> roles,
      Set<Permission> held) {
    this.workspace = Objects.requireNonNull(workspace, "workspace");
    this.roles = List.copyOf(roles);
    this.held = Collections.unmodifiableSet(held);
  }

  // WHY: quem administra a plataforma tem todas as permissões em qualquer
  // workspace, participe dele ou não.
  public static Grants of(Workspace workspace, List<Role> roles, Actor actor,
      Optional<Membership> membership) {
    if (actor.platformAdmin()) {
      return new Grants(workspace, roles, Permission.all());
    }
    Membership member = membership.orElseThrow(Grants::notParticipating);
    return new Grants(workspace, roles, permissionsOf(member.roles(), roles));
  }

  /**
   * Recusa quem não participa do workspace, a menos que administre a
   * plataforma. Não depende do workspace, então pode vir antes de lê-lo.
   */
  public static void requireParticipation(Actor actor,
      Optional<Membership> membership) {
    if (!actor.platformAdmin() && membership.isEmpty()) {
      throw notParticipating();
    }
  }

  public static Set<Permission> permissionsOf(Set<RoleId> assigned,
      Collection<Role> roles) {
    Set<Permission> permissions = EnumSet.noneOf(Permission.class);
    for (Role role : roles) {
      if (assigned.contains(role.id())) {
        permissions.addAll(role.permissions());
      }
    }
    return permissions;
  }

  public Workspace workspace() {
    return workspace;
  }

  public List<Role> roles() {
    return roles;
  }

  public Set<Permission> held() {
    return held;
  }

  public Role newRole(RoleId id, String name, Set<Permission> permissions) {
    require(Permission.ROLES_MANAGE);
    requireAll(permissions);
    return Role.create(id, name, permissions);
  }

  // WHY: editar um papel com mais permissões que as do ator seria um jeito de
  // rebaixar quem está acima dele.
  public Role changedRole(RoleId id, String name,
      Set<Permission> permissions) {
    require(Permission.ROLES_MANAGE);
    Role current = role(id)
        .orElseThrow(() -> AccessError.notFound("Papel não encontrado"));
    requireAll(current.permissions());
    requireAll(permissions);
    return current.changedTo(name, permissions);
  }

  public Membership newMember(PersonId person, Set<RoleId> assigned) {
    requireAssignable(assigned);
    return Membership.create(workspace.id(), person, assigned);
  }

  public Membership reassigned(Membership current, Set<RoleId> assigned) {
    requireAssignable(assigned);
    requireAll(permissionsOf(current.roles(), roles));
    return current.withRoles(assigned);
  }

  public void requireRemovable(Membership member) {
    requireMemberManagement();
    requireAll(permissionsOf(member.roles(), roles));
  }

  public void requireMemberManagement() {
    require(Permission.MEMBERS_MANAGE);
  }

  /**
   * Recusa a concessão destes papéis: sem {@code members:manage}, com papel que
   * o workspace não tem ou com permissão que o ator não tem.
   */
  public void requireAssignable(Set<RoleId> assigned) {
    requireMemberManagement();
    for (RoleId id : assigned) {
      if (role(id).isEmpty()) {
        throw AccessError.invalidInput("Papel desconhecido: " + id.value());
      }
    }
    requireAll(permissionsOf(assigned, roles));
  }

  private void require(Permission permission) {
    if (!held.contains(permission)) {
      throw AccessError.forbidden(
          "Você não tem a permissão " + permission.code() + " neste workspace");
    }
  }

  private void requireAll(Set<Permission> permissions) {
    if (!held.containsAll(permissions)) {
      throw AccessError
          .forbidden(
              "Você não pode conceder ou retirar permissões que não tem");
    }
  }

  private static AccessError notParticipating() {
    return AccessError.forbidden("Você não participa deste workspace");
  }

  private Optional<Role> role(RoleId id) {
    return roles.stream().filter(role -> role.id().equals(id)).findFirst();
  }
}
