package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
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

  public record Command(Actor actor, WorkspaceId workspace, GroupId group) {
  }

  private final ResolveGrants resolveGrants;
  private final Groups groups;

  public DeleteGroup(ResolveGrants resolveGrants, Groups groups) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.groups = Objects.requireNonNull(groups, "groups");
  }

  // WHY: a permissão vem antes de buscar o agrupamento, para quem não administra
  // o workspace não descobrir se ele existe (ADR 0033).
  public Uni<DirectoryGroup> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireDirectoryManagement)
        .flatMap(grants -> groups.find(command.workspace(), command.group()))
        .onItem().ifNull()
        .failWith(() -> AccessError.notFound("Agrupamento não encontrado"))
        .flatMap(group -> groups.delete(command.workspace(), group)
            .replaceWith(group));
  }
}
