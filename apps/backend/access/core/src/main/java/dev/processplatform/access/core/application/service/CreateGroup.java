package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;

public final class CreateGroup {

  public record Command(Actor actor, WorkspaceId workspace, GroupKind kind,
      String name, Set<PersonId> members) {
  }

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final Groups groups;
  private final Supplier<GroupId> newGroupId;

  public CreateGroup(ResolveGrants resolveGrants, Memberships memberships,
      Groups groups, Supplier<GroupId> newGroupId) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.newGroupId = Objects.requireNonNull(newGroupId, "newGroupId");
  }

  public Uni<DirectoryGroup> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement)
        .flatMap(grants -> memberships.in(command.workspace())
            .map(participants -> grants.newGroup(newGroupId.get(),
                command.kind(), command.name(), command.members(),
                participants)))
        .flatMap(group -> groups.add(command.workspace(), group));
  }
}
