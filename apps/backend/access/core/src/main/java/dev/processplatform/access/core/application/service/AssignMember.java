package dev.processplatform.access.core.application.service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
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
      Set<RoleId> roles, ExpectedRevision revision) {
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
            .saveGranting(assignable.membership(), assignable.granted(),
                keyed.receipt(assignable.saved()))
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
                .flatMap(directory -> memberships
                    .find(command.workspace(), command.person())
                    .map(current -> assignable(grants, command, current, person,
                        directory)))));
  }

  private Uni<Person> known(PersonId person) {
    return people.find(person).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Pessoa não encontrada"));
  }

  private static Assignable assignable(Grants grants, Command command,
      Membership current, Person person, List<DirectoryGroup> directory) {
    command.revision().requireMatches(versionOf(current), "O membro");
    if (current == null) {
      Membership added = grants.newMember(command.person(), command.roles());
      return new Assignable(added, added.roles(), person, directory);
    }
    Membership changed = grants.reassigned(current, command.roles());
    Set<RoleId> granted = new HashSet<>(changed.roles());
    granted.removeAll(current.roles());
    return new Assignable(changed, granted, person, directory);
  }

  private static long versionOf(Membership current) {
    return current == null
        ? ExpectedRevision.absent().value()
        : current.version();
  }

  private record Assignable(Membership membership, Set<RoleId> granted,
      Person person, List<DirectoryGroup> directory) {

    WorkspaceMember memberOf(Membership saved) {
      return WorkspaceMember.of(saved, person, directory);
    }

    WorkspaceMember saved() {
      return memberOf(membership.savedAs(membership.version() + 1))
          .withoutGroupMembers();
    }
  }
}
