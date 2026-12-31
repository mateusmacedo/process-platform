package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Apaga um agrupamento de fato, com ou sem pessoas nele, e devolve o que foi
 * apagado.
 *
 * <p>
 * NOTE: a tarefa que o tinha como candidato continua citando o id dele, e quem
 * distribui indica outro: este serviço não sabe das tarefas (ADR 0024).
 */
public final class DeleteGroup {

  public record Command(Actor actor, WorkspaceId workspace, GroupId group,
      ExpectedRevision revision) {
  }

  private final ResolveGrants resolveGrants;
  private final Groups groups;
  private final Receipts receipts;

  public DeleteGroup(ResolveGrants resolveGrants, Groups groups,
      Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.groups = Objects.requireNonNull(groups, "groups");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  /** NOTE: a repetição não devolve o agrupamento: o recibo não o guarda. */
  public Uni<Replayable<DirectoryGroup>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.runWithoutResponse(
        () -> found(command).flatMap(group -> groups
            .delete(command.workspace(), group, keyed.receipt(null))
            .replaceWith(group)));
  }

  // WHY: a permissão vem antes de buscar o agrupamento, para quem não administra
  // o workspace não descobrir se ele existe (ADR 0033).
  private Uni<DirectoryGroup> found(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement)
        .flatMap(grants -> groups.find(command.workspace(), command.group()))
        .onItem().ifNull()
        .failWith(() -> AccessError.notFound("Agrupamento não encontrado"))
        .invoke(group -> command.revision().requireMatches(group.version(),
            "O agrupamento"));
  }
}
