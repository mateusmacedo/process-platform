package dev.processplatform.integration.core.application.service;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
import io.smallrye.mutiny.Uni;

/** A consulta da situação do workspace: ativo, excluído ou sem resposta. */
public final class StubWorkspaceStatus implements WorkspaceStatusQuery {

  private boolean deleted;
  private boolean unavailable;
  private int questions;

  public void deleted() {
    deleted = true;
  }

  public void unavailable() {
    unavailable = true;
  }

  public int questions() {
    return questions;
  }

  @Override
  public Uni<Boolean> isDeleted(WorkspaceId workspace) {
    questions++;
    if (unavailable) {
      return Uni.createFrom().failure(IntegrationError
          .workspaceStatusUnavailable(
              new IllegalStateException("access indisponível")));
    }
    return Uni.createFrom().item(deleted);
  }
}
