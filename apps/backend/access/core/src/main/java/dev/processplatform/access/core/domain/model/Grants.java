package dev.processplatform.access.core.domain.model;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.AccessError;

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
  // workspace, participe dele ou não. O vínculo pendente não dá permissão: o
  // convite só vale a partir do primeiro acesso, que o ativa antes de qualquer
  // consulta (ADR 0033).
  public static Grants of(Workspace workspace, List<Role> roles, Actor actor,
      Optional<Membership> membership) {
    if (actor.platformAdmin()) {
      return new Grants(workspace, roles, Permission.all());
    }
    Membership member = membership.filter(found -> !found.pending())
        .orElseThrow(Grants::notParticipating);
    return new Grants(workspace, roles, permissionsOf(member.roles(), roles));
  }

  /**
   * Recusa quem não participa do workspace, a menos que administre a
   * plataforma. Não depende do workspace, então pode vir antes de lê-lo.
   */
  public static void requireParticipation(Actor actor,
      Optional<Membership> membership) {
    boolean participates = membership.filter(found -> !found.pending())
        .isPresent();
    if (!actor.platformAdmin() && !participates) {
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
  // rebaixar quem está acima dele. O último papel com roles:manage não perde
  // essa permissão, como não pode ser excluído; o 403 vem antes do 409, para
  // quem não pode editar o papel não saber o que os outros papéis têm.
  public Role changedRole(RoleId id, String name,
      Set<Permission> permissions) {
    require(Permission.ROLES_MANAGE);
    Role current = role(id)
        .orElseThrow(() -> AccessError.notFound("Papel não encontrado"));
    requireAll(current.permissions());
    requireAll(permissions);
    requireRoleManagerRemains(current, permissions);
    return current.changedTo(name, permissions);
  }

  // WHY: excluir um papel só retira permissão de quem o tem, e o papel em uso é
  // recusado; por isso não vale a regra de "só concede o que tem" do
  // changedRole. O último papel com roles:manage é checado antes do uso, porque
  // quem administra os papéis quase sempre o tem, e o motivo mais específico
  // seria sempre coberto pelo "em uso".
  public Role deletedRole(RoleId id, Collection<Membership> members) {
    require(Permission.ROLES_MANAGE);
    Role current = role(id)
        .orElseThrow(() -> AccessError.notFound("Papel não encontrado"));
    requireRoleManagerRemains(current, Set.of());
    requireUnused(current, members);
    return current;
  }

  public void requireWorkspaceManagement() {
    require(Permission.WORKSPACE_MANAGE);
  }

  public void requireRoleManagement() {
    require(Permission.ROLES_MANAGE);
  }

  public Workspace renamedWorkspace(String name) {
    requireWorkspaceManagement();
    return workspace.renamedTo(name);
  }

  public Workspace deletedWorkspace() {
    require(Permission.WORKSPACE_MANAGE);
    return workspace.markedDeleted();
  }

  public Membership newMember(PersonId person, Set<RoleId> assigned) {
    requireAssignable(assigned);
    return Membership.create(workspace.id(), person, assigned);
  }

  public Membership invitedMember(PersonId person, Set<RoleId> assigned,
      Instant invitedAt) {
    requireAssignable(assigned);
    return Membership.invite(workspace.id(), person, assigned, invitedAt);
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

  // WHY: agrupamento e atributo dizem quem responde pelo trabalho, e não o que
  // a pessoa pode fazer. Por isso basta administrar o workspace, e não vale a
  // regra de só conceder o que se tem.
  public void requireDirectoryManagement() {
    require(Permission.WORKSPACE_MANAGE);
  }

  public DirectoryGroup newGroup(GroupId id, GroupKind kind, String name,
      Set<PersonId> members, Collection<Membership> participants) {
    requireDirectoryManagement();
    requireParticipants(members, participants);
    return DirectoryGroup.create(id, kind, name, members);
  }

  public DirectoryGroup changedGroup(DirectoryGroup current, String name,
      Set<PersonId> members, Collection<Membership> participants) {
    requireDirectoryManagement();
    requireParticipants(members, participants);
    return current.changedTo(name, members);
  }

  public Membership memberWithAttributes(Membership current,
      MemberAttributes attributes) {
    requireDirectoryManagement();
    return current.withAttributes(attributes);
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
          "Você não tem a permissão " + permission.code() + " neste espaço");
    }
  }

  private void requireAll(Set<Permission> permissions) {
    if (!held.containsAll(permissions)) {
      throw AccessError
          .forbidden(
              "Você não pode conceder ou retirar permissões que não tem");
    }
  }

  // NOTE: remaining são as permissões que o papel mantém depois da mudança;
  // na exclusão, nenhuma.
  private void requireRoleManagerRemains(Role changed,
      Set<Permission> remaining) {
    boolean losesRolesManage = changed.permissions()
        .contains(Permission.ROLES_MANAGE)
        && !remaining.contains(Permission.ROLES_MANAGE);
    boolean anotherManages = roles.stream()
        .filter(role -> !role.id().equals(changed.id()))
        .anyMatch(role -> role.permissions().contains(Permission.ROLES_MANAGE));
    if (losesRolesManage && !anotherManages) {
      throw AccessError.lastAdminRole(
          "Este é o último papel que administra papéis neste espaço");
    }
  }

  private static void requireUnused(Role deleted,
      Collection<Membership> members) {
    boolean inUse = members.stream()
        .anyMatch(member -> member.roles().contains(deleted.id()));
    if (inUse) {
      throw AccessError.roleInUse(
          "O papel está atribuído a membros; tire-o deles antes de excluir");
    }
  }

  private static void requireParticipants(Set<PersonId> members,
      Collection<Membership> participants) {
    Set<PersonId> known = participants.stream().map(Membership::person)
        .collect(Collectors.toSet());
    for (PersonId member : members) {
      if (!known.contains(member)) {
        throw AccessError.invalidInput(
            "A pessoa não participa deste espaço: " + member.value());
      }
    }
  }

  private static AccessError notParticipating() {
    return AccessError.forbidden("Você não participa deste espaço");
  }

  private Optional<Role> role(RoleId id) {
    return roles.stream().filter(role -> role.id().equals(id)).findFirst();
  }
}
