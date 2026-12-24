package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Um membro do workspace, com o nome e o e-mail da pessoa, os agrupamentos e os
 * atributos dela. Qualquer membro o vê, como os membros na leitura do
 * workspace; a pessoa que não participa dele responde como não encontrada, e é
 * assim que outro serviço sabe se ela participa e em que agrupamentos está.
 */
public final class ViewMember {

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final People people;
  private final Groups groups;

  public ViewMember(ResolveGrants resolveGrants, Memberships memberships,
      People people, Groups groups) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.people = Objects.requireNonNull(people, "people");
    this.groups = Objects.requireNonNull(groups, "groups");
  }

  public Uni<WorkspaceMember> execute(Actor actor, WorkspaceId workspace,
      PersonId person) {
    Objects.requireNonNull(person, "person");
    return resolveGrants.execute(actor, workspace)
        .flatMap(grants -> memberships.find(workspace, person)).onItem()
        .ifNull()
        .failWith(() -> AccessError.notFound("Membro não encontrado"))
        .flatMap(membership -> people.find(person)
            .invoke(ViewMember::requireActive)
            .flatMap(found -> groups.in(workspace).map(
                directory -> WorkspaceMember.of(membership, found,
                    directory))));
  }

  private static void requireActive(Person found) {
    if (found != null && !found.active()) {
      throw AccessError.notFound("Membro não encontrado");
    }
  }
}
