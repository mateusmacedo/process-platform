package dev.processplatform.board.consumer.adapters.out.rest;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.machine.client.WorkspaceStatusAnswers;
import dev.processplatform.machine.client.WorkspaceStatusClient;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * A situação do workspace no {@code access}, com o token de máquina do serviço.
 *
 * <p>
 * WHY: a falta de resposta é registrada aqui, porque o núcleo a recupera sem que
 * nada suba até o gatilho.
 */
@ApplicationScoped
public class AccessWorkspaceStatus implements WorkspaceStatusQuery {

  private final WorkspaceStatusClient access;

  AccessWorkspaceStatus(@RestClient WorkspaceStatusClient access) {
    this.access = access;
  }

  @Override
  public Uni<Boolean> isDeleted(WorkspaceId workspace) {
    return WorkspaceStatusAnswers
        .isDeleted(access.status(workspace.value(), null));
  }
}
