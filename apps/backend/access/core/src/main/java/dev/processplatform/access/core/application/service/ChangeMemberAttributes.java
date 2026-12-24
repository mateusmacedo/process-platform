package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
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
      MemberAttributes attributes) {
  }

  /** O membro depois da mudança e as chaves que ela mexeu, sem os valores. */
  public record Changed(WorkspaceMember member, Set<String> keys) {
  }

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final People people;
  private final Groups groups;

  public ChangeMemberAttributes(ResolveGrants resolveGrants,
      Memberships memberships, People people, Groups groups) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.people = Objects.requireNonNull(people, "people");
    this.groups = Objects.requireNonNull(groups, "groups");
  }

  // WHY: a permissão vem antes de buscar o membro, para quem não administra o
  // workspace não descobrir quem participa por este caminho (ADR 0033).
  public Uni<Changed> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement)
        .flatMap(grants -> memberships
            .find(command.workspace(), command.person()).onItem().ifNull()
            .failWith(() -> AccessError.notFound("Membro não encontrado"))
            .flatMap(read -> change(grants, command, read)));
  }

  private Uni<Changed> change(Grants grants, Command command,
      Membership read) {
    Membership changed = grants.memberWithAttributes(read,
        command.attributes());
    Set<String> keys = command.attributes().changedSince(read.attributes());
    return people.find(command.person())
        .flatMap(person -> groups.in(command.workspace())
            .flatMap(directory -> memberships.save(changed)
                .map(saved -> new Changed(
                    WorkspaceMember.of(saved, person, directory), keys))));
  }
}
