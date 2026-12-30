package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.WorkspaceId;

/**
 * Quem fica sabendo, na hora em que acontece, que a situação de um workspace
 * ficou sem resposta.
 */
public interface WorkspaceStatusNotices {

  void unanswered(WorkspaceId workspace, Throwable cause);
}
