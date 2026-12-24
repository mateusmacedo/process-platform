package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code members} são todas as pessoas do agrupamento depois da mudança,
 * e não só as que entraram.
 */
public final class UpdateGroup {

  public record Command(Actor actor, WorkspaceId workspace, GroupId group,
      String name, Set<PersonId> members) {
  }

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final Groups groups;

  public UpdateGroup(ResolveGrants resolveGrants, Memberships memberships,
      Groups groups) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
  }

  // WHY: a permissão vem antes de buscar o agrupamento, para quem não administra
  // o workspace não descobrir se ele existe (ADR 0033).
  public Uni<DirectoryGroup> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement)
        .flatMap(grants -> groups.find(command.workspace(), command.group())
            .onItem().ifNull()
            .failWith(() -> AccessError.notFound("Agrupamento não encontrado"))
            .flatMap(read -> change(grants, command, read)));
  }

  private Uni<DirectoryGroup> change(Grants grants, Command command,
      DirectoryGroup read) {
    return memberships.in(command.workspace())
        .map(participants -> grants.changedGroup(read, command.name(),
            command.members(), participants))
        .flatMap(changed -> groups.replace(command.workspace(), read,
            changed));
  }
}
