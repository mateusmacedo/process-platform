package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Troca os atributos de um membro no diretório do workspace.
 *
 * <p>
 * NOTE: {@code attributes} são todos os atributos do membro depois da mudança;
 * o que não vem sai.
 */
public final class ChangeMemberAttributes {

  public record Command(Actor actor, WorkspaceId workspace, PersonId person,
      MemberAttributes attributes, ExpectedRevision revision) {
  }

  /** O membro depois da mudança e as chaves que ela mexeu, sem os valores. */
  public record Changed(WorkspaceMember member, Set<String> keys) {
  }

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final People people;
  private final Groups groups;
  private final Receipts receipts;

  public ChangeMemberAttributes(ResolveGrants resolveGrants,
      Memberships memberships, People people, Groups groups,
      Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.people = Objects.requireNonNull(people, "people");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Changed>> execute(Command command, CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> directoryManager(command),
        receipt -> receipt.result(Changed.class),
        () -> pending(command).flatMap(pending -> memberships
            .save(pending.membership(), keyed.receipt(pending.saved()))
            .map(pending::changedAs)));
  }

  private Uni<Grants> directoryManager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement);
  }

  // WHY: a permissão vem antes de buscar o membro, para quem não administra o
  // workspace não descobrir quem participa por este caminho (ADR 0033).
  private Uni<Pending> pending(Command command) {
    return directoryManager(command)
        .flatMap(grants -> memberships
            .find(command.workspace(), command.person()).onItem().ifNull()
            .failWith(() -> AccessError.notFound("Membro não encontrado"))
            .invoke(read -> command.revision().requireMatches(read.version(),
                "O membro"))
            .flatMap(read -> pending(grants, command, read)));
  }

  private Uni<Pending> pending(Grants grants, Command command,
      Membership read) {
    Membership changed = grants.memberWithAttributes(read,
        command.attributes());
    Set<String> keys = command.attributes().changedSince(read.attributes());
    return people.find(command.person())
        .flatMap(person -> groups.in(command.workspace())
            .map(directory -> new Pending(changed, person, directory, keys)));
  }

  private record Pending(Membership membership, Person person,
      List<DirectoryGroup> directory, Set<String> keys) {

    Changed changedAs(Membership saved) {
      return new Changed(WorkspaceMember.of(saved, person, directory), keys);
    }

    Changed saved() {
      Membership saved = membership.savedAs(membership.version() + 1);
      return new Changed(
          WorkspaceMember.of(saved, person, directory).withoutGroupMembers(),
          keys);
    }
  }
}
