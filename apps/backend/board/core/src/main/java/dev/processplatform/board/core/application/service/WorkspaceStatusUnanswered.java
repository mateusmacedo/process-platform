package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * O {@code access} não respondeu a situação do workspace. Quem tinha pedido o
 * efeito registra qual deles ficou sem resposta.
 */
public class WorkspaceStatusUnanswered extends IllegalStateException {

  private static final long serialVersionUID = 1L;

  private final String workspaceId;

  public WorkspaceStatusUnanswered(WorkspaceId workspace, Throwable cause) {
    super("A situação do workspace não foi respondida", cause);
    this.workspaceId = workspace.value();
  }

  public String workspaceId() {
    return workspaceId;
  }
}
