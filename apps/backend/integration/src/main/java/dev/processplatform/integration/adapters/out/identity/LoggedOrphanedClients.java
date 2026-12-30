package dev.processplatform.integration.adapters.out.identity;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.logging.Logger;

import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.OrphanedMachineClients;

/**
 * NOTE: o client órfão não emite nada aceito, mas só sai do pool à mão; a linha
 * traz o id dele, que não é segredo.
 */
@ApplicationScoped
public class LoggedOrphanedClients implements OrphanedMachineClients {

  private static final Logger LOG = Logger
      .getLogger(LoggedOrphanedClients.class);

  @Override
  public void left(WorkspaceId workspace, String clientId, Throwable cause) {
    LOG.errorf(cause,
        "Machine client left without an integration workspaceId=%s clientId=%s",
        workspace.value(), clientId);
  }
}
