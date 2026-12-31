package dev.processplatform.task.core.domain.port.out;

import dev.processplatform.task.core.domain.model.WorkspaceId;

/** Registra as mudanças que a leitura deixou de fora para quem as pediu. */
public interface HiddenChanges {

  void hidden(WorkspaceId workspace, int count);
}
