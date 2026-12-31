package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code members} são todas as pessoas do agrupamento depois da mudança,
 * e não só as que entraram.
 */
public final class UpdateGroup {

  public record Command(Actor actor, WorkspaceId workspace, GroupId group,
      String name, Set<PersonId> members, ExpectedRevision revision) {
  }

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final Groups groups;
  private final Receipts receipts;

  public UpdateGroup(ResolveGrants resolveGrants, Memberships memberships,
      Groups groups, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<DirectoryGroup>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> directoryManager(command),
        receipt -> receipt.result(DirectoryGroup.class),
        () -> change(command).flatMap(change -> groups.replace(
            command.workspace(), change.read(), change.changed(),
            keyed.receipt(change.changed()
                .savedAs(change.changed().version() + 1)))));
  }

  private Uni<Grants> directoryManager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement);
  }

  // WHY: a permissão vem antes de buscar o agrupamento, para quem não administra
  // o workspace não descobrir se ele existe (ADR 0033).
  private Uni<Change> change(Command command) {
    return directoryManager(command)
        .flatMap(grants -> groups.find(command.workspace(), command.group())
            .onItem().ifNull()
            .failWith(() -> AccessError.notFound("Agrupamento não encontrado"))
            .invoke(read -> command.revision().requireMatches(read.version(),
                "O agrupamento"))
            .flatMap(read -> changed(grants, command, read)
                .map(changed -> new Change(read, changed))));
  }

  private Uni<DirectoryGroup> changed(Grants grants, Command command,
      DirectoryGroup read) {
    return memberships.in(command.workspace())
        .map(participants -> grants.changedGroup(read, command.name(),
            command.members(), participants));
  }

  private record Change(DirectoryGroup read, DirectoryGroup changed) {
  }
}
