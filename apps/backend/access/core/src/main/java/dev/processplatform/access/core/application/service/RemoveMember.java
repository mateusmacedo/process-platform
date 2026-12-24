package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;

/**
 * Tira a pessoa do workspace e dos agrupamentos dele, de uma vez, e devolve os
 * agrupamentos que ela deixou, já sem ela.
 */
public final class RemoveMember {

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final Groups groups;

  public RemoveMember(ResolveGrants resolveGrants, Memberships memberships,
      Groups groups) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
  }

  // WHY: o members:manage vem antes de buscar o membro, para quem não gerencia
  // membros não descobrir quem participa por este caminho (ADR 0033). Ele basta
  // também para os agrupamentos: a pessoa sai deles porque saiu do workspace.
  public Uni<List<DirectoryGroup>> execute(Actor actor, WorkspaceId workspace,
      PersonId person) {
    Objects.requireNonNull(person, "person");
    return resolveGrants.execute(actor, workspace)
        .invoke(Grants::requireMemberManagement)
        .flatMap(grants -> memberships.find(workspace, person).onItem()
            .ifNull()
            .failWith(() -> AccessError.notFound("Membro não encontrado"))
            .invoke(grants::requireRemovable))
        .flatMap(this::remove);
  }

  private Uni<List<DirectoryGroup>> remove(Membership member) {
    return groups.in(member.workspace())
        .map(directory -> leftBy(member.person(), directory))
        .flatMap(left -> memberships.remove(member, left).replaceWith(left));
  }

  private static List<DirectoryGroup> leftBy(PersonId person,
      List<DirectoryGroup> directory) {
    return directory.stream().filter(group -> group.includes(person))
        .map(group -> group.without(person)).toList();
  }
}
