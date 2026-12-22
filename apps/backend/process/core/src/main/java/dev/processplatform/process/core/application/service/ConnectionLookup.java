package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Connections;
import io.smallrye.mutiny.Uni;

/**
 * Quem lê as conexões e a leitura de uma conexão do workspace, que recusa com
 * {@code connection_not_found} a de outro workspace: ela não existe para quem
 * pede (ADR 0033).
 */
final class ConnectionLookup {

  static final String MISSING = "Conexão não encontrada.";

  private ConnectionLookup() {
  }

  /**
   * Lê as conexões quem desenha processos ({@code processes:read}, para
   * escolher a conexão do bloco) e quem administra o workspace; o client de
   * máquina do {@code run} tem a leitura de processos. Os outros recebem
   * {@code forbidden}.
   */
  static void requireReader(WorkspaceGrants granted) {
    if (granted.allows(ProcessPermission.MANAGE_WORKSPACE)) {
      return;
    }
    granted.require(ProcessPermission.READ);
  }

  static Uni<Connection> require(Connections connections,
      WorkspaceId workspace, ConnectionId id) {
    return connections.find(workspace, id).onItem().ifNull()
        .failWith(() -> ProcessError.connectionNotFound(MISSING));
  }
}
