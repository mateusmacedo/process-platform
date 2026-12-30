package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

/**
 * A situação que outro serviço consulta antes de um efeito sem pessoa: termina
 * sem valor no workspace ativo e falha com {@code not_found} no excluído ou
 * inexistente, sem distinguir um do outro (ADR 0046).
 */
public final class CheckWorkspaceStatus {

  private final Workspaces workspaces;

  public CheckWorkspaceStatus(Workspaces workspaces) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
  }

  public Uni<Void> execute(WorkspaceId id) {
    return workspaces.find(id).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Workspace não encontrado"))
        .replaceWithVoid();
  }
}
