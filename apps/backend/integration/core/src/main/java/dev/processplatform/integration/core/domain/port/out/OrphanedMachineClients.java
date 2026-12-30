package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.WorkspaceId;

/**
 * O client de máquina que ficou sem integração porque o apagamento dele falhou.
 * Recebe só o id: o segredo nunca passa por aqui.
 */
@FunctionalInterface
public interface OrphanedMachineClients {

  void left(WorkspaceId workspace, String clientId, Throwable cause);
}
