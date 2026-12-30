package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: serve tanto para incluir uma pessoa quanto para trocar os papéis de
 * quem já participa, sem mexer nos agrupamentos nem nos atributos dela. A pessoa
 * precisa ter entrado ao menos uma vez, porque só então ela tem id interno.
 */
public final class AssignMember {

  public record Command(Actor actor, WorkspaceId workspace, PersonId person,
      Set<RoleId> roles) {
  }

  private final ResolveGrants resolveGrants;
  private final People people;
  private final Memberships memberships;
  private final Groups groups;
  private final Receipts receipts;

  public AssignMember(ResolveGrants resolveGrants, People people,
      Memberships memberships, Groups groups, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.people = Objects.requireNonNull(people, "people");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<WorkspaceMember>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> memberManager(command),
        receipt -> receipt.result(WorkspaceMember.class),
        () -> assignable(command).flatMap(assignable -> memberships
            .save(assignable.membership(), keyed.receipt(assignable.saved()))
            .map(assignable::memberOf)));
  }

  private Uni<Grants> memberManager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireMemberManagement);
  }

  // WHY: as regras que não dependem da pessoa vêm antes de buscá-la, para quem
  // não gerencia membros não descobrir se um ID de pessoa existe (ADR 0033).
  private Uni<Assignable> assignable(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(grants -> grants.requireAssignable(command.roles()))
        .flatMap(grants -> known(command.person())
            .flatMap(person -> groups.in(command.workspace())
                .flatMap(directory -> membershipFor(grants, command)
                    .map(membership -> new Assignable(membership, person,
                        directory)))));
  }

  private Uni<Membership> membershipFor(Grants grants, Command command) {
    return memberships.find(command.workspace(), command.person())
        .map(current -> assigned(grants, command, current));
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

  private record Assignable(Membership membership, Person person,
      List<DirectoryGroup> directory) {

    WorkspaceMember memberOf(Membership saved) {
      return WorkspaceMember.of(saved, person, directory);
    }

    WorkspaceMember saved() {
      return memberOf(membership.savedAs(membership.version() + 1))
          .withoutGroupMembers();
    }
  }
}
