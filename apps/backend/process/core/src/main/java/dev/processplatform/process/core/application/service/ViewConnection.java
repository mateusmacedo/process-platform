package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Uma conexão do workspace, para quem desenha processos, para quem administra
 * o workspace e para o worker do {@code run}, que a lê com o token de máquina
 * antes de chamar a atividade (ADR 0044), com o mesmo escopo de leitura das
 * versões publicadas.
 */
public final class ViewConnection {

  public record Command(WorkspaceId workspace, ConnectionId connection) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(connection, "connection");
    }
  }

  private final Grants grants;
  private final Connections connections;

  public ViewConnection(Grants grants, Connections connections) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
  }

  public Uni<Connection> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(ConnectionLookup::requireReader)
        .flatMap(granted -> ConnectionLookup.require(connections,
            command.workspace(), command.connection()));
  }
}
