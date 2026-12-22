package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: serve tanto para incluir uma pessoa quanto para trocar os papéis de
 * quem já participa. A pessoa precisa ter entrado ao menos uma vez, porque só
 * então ela tem id interno.
 */
public final class AssignMember {

  public record Command(Actor actor, WorkspaceId workspace, PersonId person,
      Set<RoleId> roles) {
  }

  private final ResolveGrants resolveGrants;
  private final People people;
  private final Memberships memberships;

  public AssignMember(ResolveGrants resolveGrants, People people,
      Memberships memberships) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.people = Objects.requireNonNull(people, "people");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  // WHY: as regras que não dependem da pessoa vêm antes de buscá-la, para quem
  // não gerencia membros não descobrir se um ID de pessoa existe (ADR 0033).
  public Uni<WorkspaceMember> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(grants -> grants.requireAssignable(command.roles()))
        .flatMap(grants -> known(command.person())
            .flatMap(person -> memberships
                .find(command.workspace(), command.person())
                .map(current -> assigned(grants, command, current))
                .flatMap(memberships::save)
                .map(saved -> new WorkspaceMember(saved, person.profile()))));
  }

  private Uni<Person> known(PersonId person) {
    return people.find(person).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"));
  }

  private static Membership assigned(Grants grants, Command command,
      Membership current) {
    if (current == null) {
      return grants.newMember(command.person(), command.roles());
    }
    return grants.reassigned(current, command.roles());
  }
}
