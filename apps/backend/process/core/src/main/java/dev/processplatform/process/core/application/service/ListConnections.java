package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * As conexões do workspace, por nome (ADR 0044), para quem o administra e para
 * quem desenha processos, que escolhe a conexão de cada bloco.
 */
public final class ListConnections {

  public record Command(WorkspaceId workspace) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  private final Grants grants;
  private final Connections connections;

  public ListConnections(Grants grants, Connections connections) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.connections = Objects.requireNonNull(connections, "connections");
  }

  public Uni<List<Connection>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(ConnectionLookup::requireReader)
        .flatMap(granted -> connections.list(command.workspace()));
  }
}
